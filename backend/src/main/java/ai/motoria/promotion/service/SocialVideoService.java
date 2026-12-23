package ai.motoria.promotion.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.port.ListingPromotionSnapshot;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.promotion.domain.SocialVideo;
import ai.motoria.promotion.domain.SocialVideoKind;
import ai.motoria.promotion.domain.SocialVideoStatus;
import ai.motoria.promotion.domain.SocialVideoVoice;
import ai.motoria.promotion.domain.VideoSpec;
import ai.motoria.promotion.dto.VideoRequests;
import ai.motoria.promotion.dto.VideoViews;
import ai.motoria.promotion.exception.PromotionErrorCodes;
import ai.motoria.promotion.repository.SocialVideoRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Videos for the social networks (add-videos-redes): script, recordings per scene and the queue of a separate render
 * worker. The same vertical video serves TikTok, Instagram and Facebook Reels and YouTube Shorts.
 */
@ApplicationScoped
public class SocialVideoService {

    static final long MAX_AUDIO_BYTES = 5L * 1024 * 1024;
    /** A voice-over covers the whole video (up to about a minute). */
    static final long MAX_OVERDUB_BYTES = 10L * 1024 * 1024;
    static final long MAX_VIDEO_BYTES = 18L * 1024 * 1024;
    static final long MAX_COVER_BYTES = 2L * 1024 * 1024;
    static final List<String> NETWORKS = List.of("TIKTOK", "INSTAGRAM", "FACEBOOK", "YOUTUBE");
    private static final int MAX_PAGE_SIZE = 50;
    private static final Duration STALE_AFTER = Duration.ofMinutes(15);
    private static final Map<String, String> AUDIO_TYPES = Map.of(
            "audio/webm", "webm", "audio/ogg", "ogg", "audio/mp4", "m4a", "audio/mpeg", "mp3",
            "audio/wav", "wav", "audio/x-wav", "wav", "audio/aac", "aac");

    @Inject
    SocialVideoRepository repository;

    @Inject
    ListingPromotionPort listingPort;

    @Inject
    MediaPort mediaPort;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "motoria.promotion.video.site-label", defaultValue = "motoriacr.com")
    String siteLabel;

    Clock clock = Clock.systemUTC();

    @Transactional
    public VideoViews.SocialVideo create(VideoRequests.Create request) {
        VideoSpec spec;
        ListingPromotionSnapshot listing = null;
        if (request.kind() == SocialVideoKind.LISTING) {
            if (request.listingId() == null) {
                throw new BusinessRuleException(PromotionErrorCodes.SOCIAL_VIDEO_LISTING_REQUIRED,
                        "A listing video needs a listing");
            }
            listing = publishedListing(request.listingId());
            if (listing.photos().stream().noneMatch(p -> p.publicUrl() != null)) {
                throw new BusinessRuleException(PromotionErrorCodes.SOCIAL_VIDEO_LISTING_WITHOUT_PHOTO,
                        "The listing has no public photo");
            }
            spec = SocialVideoScripts.listing(listing, siteLabel);
        } else {
            spec = SocialVideoScripts.tips(siteLabel);
        }
        SocialVideo video = SocialVideo.draft(request.kind(),
                request.kind() == SocialVideoKind.LISTING ? request.listingId() : null,
                request.avatar(), request.voice(), write(spec), spec.scenes().size());
        repository.persist(video);
        return toView(video, listing);
    }

    public PageResponse<VideoViews.SocialVideo> list(SocialVideoStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        List<VideoViews.SocialVideo> items = repository.page(status, safePage, safeSize).stream()
                .map(video -> toView(video, lookup(video))).toList();
        return new PageResponse<>(items, safePage, safeSize, repository.countMatching(status));
    }

    public VideoViews.SocialVideo get(UUID id) {
        SocialVideo video = find(id);
        return toView(video, lookup(video));
    }

    @Transactional
    public VideoViews.SocialVideo editScene(UUID id, int index, VideoRequests.EditScene request) {
        SocialVideo video = locked(id);
        VideoSpec spec = read(video.getSpec());
        checkScene(spec, index);
        VideoSpec.Scene scene = spec.scenes().get(index);
        String say = request.say().strip();
        String caption = request.caption().strip();
        if (say.equals(scene.say()) && caption.equals(scene.caption())) {
            return toView(video, lookup(video));
        }
        String dropped = guard(() -> video.editScene(index, write(spec.withScene(index, scene.withText(say, caption)))));
        deleteQuietly(dropped);
        // The voice-over said the old text: it no longer matches.
        deleteQuietly(guard(video::dropOverdub));
        return toView(video, lookup(video));
    }

    @Transactional
    public VideoViews.SocialVideo changeVoice(UUID id, VideoRequests.ChangeVoice request) {
        SocialVideo video = locked(id);
        boolean voiceChanges = video.getVoice() != request.voice();
        guard(() -> {
            video.changeVoice(request.avatar(), request.voice());
            return null;
        });
        if (voiceChanges) {
            deleteQuietly(guard(video::dropOverdub));
        }
        return toView(video, lookup(video));
    }

    /** Stores the voice of a person for one scene, as recorded in the browser. */
    @Transactional
    public VideoViews.SocialVideo record(UUID id, int index, String contentType, byte[] audio) {
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT).split(";")[0].strip();
        String extension = AUDIO_TYPES.get(type);
        if (extension == null || audio == null || audio.length < 1024 || audio.length > MAX_AUDIO_BYTES) {
            throw new BusinessRuleException(PromotionErrorCodes.SOCIAL_VIDEO_INVALID_AUDIO,
                    "The recording must be audio of at most 5 MB");
        }
        SocialVideo video = locked(id);
        checkScene(read(video.getSpec()), index);
        String key = "generated/social-videos/" + video.getId() + "/voz-" + index + "-" + UUID.randomUUID() + "." + extension;
        mediaPort.storeGeneratedFile(key, audio, type);
        String previous = guard(() -> video.recordScene(index, key));
        deleteQuietly(previous);
        deleteQuietly(guard(video::dropOverdub));
        return toView(video, lookup(video));
    }

    /**
     * Stores a voice recorded in one take while watching the finished video, and queues the video again: the worker
     * keeps the timeline, replaces the audio and moves the mouth of the avatar with this voice.
     */
    @Transactional
    public VideoViews.SocialVideo overdub(UUID id, String contentType, byte[] audio) {
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT).split(";")[0].strip();
        String extension = AUDIO_TYPES.get(type);
        if (extension == null || audio == null || audio.length < 1024 || audio.length > MAX_OVERDUB_BYTES) {
            throw new BusinessRuleException(PromotionErrorCodes.SOCIAL_VIDEO_INVALID_AUDIO,
                    "The recording must be audio of at most 10 MB");
        }
        SocialVideo video = locked(id);
        if (!video.canOverdub()) {
            throw new InvalidStateException(PromotionErrorCodes.SOCIAL_VIDEO_INVALID_STATE,
                    "Render the video once before recording over it");
        }
        if (video.getKind() == SocialVideoKind.LISTING) {
            publishedListing(video.getListingId());
        }
        String key = "generated/social-videos/" + video.getId() + "/encima-" + UUID.randomUUID() + "." + extension;
        mediaPort.storeGeneratedFile(key, audio, type);
        String previous = guard(() -> video.overdub(key));
        deleteQuietly(previous);
        return toView(video, lookup(video));
    }

    /** Back to the voice of each scene (recorded or generated). */
    @Transactional
    public VideoViews.SocialVideo removeOverdub(UUID id) {
        SocialVideo video = locked(id);
        deleteQuietly(guard(video::dropOverdub));
        return toView(video, lookup(video));
    }

    public VideoViews.MediaUrl overdubUrl(UUID id) {
        SocialVideo video = find(id);
        if (video.getOverdubKey() == null) {
            throw new NotFoundException(PromotionErrorCodes.SOCIAL_VIDEO_NOT_FOUND, "The video has no voice-over");
        }
        return url(mediaPort.generatedFileReadUrl(video.getOverdubKey()));
    }

    public VideoViews.MediaUrl recordingUrl(UUID id, int index) {
        SocialVideo video = find(id);
        List<String> keys = video.audioKeyList();
        if (index < 0 || index >= keys.size() || keys.get(index).isEmpty()) {
            throw new NotFoundException(PromotionErrorCodes.SOCIAL_VIDEO_NOT_FOUND, "The scene has no recording");
        }
        return url(mediaPort.generatedFileReadUrl(keys.get(index)));
    }

    @Transactional
    public VideoViews.SocialVideo render(UUID id) {
        SocialVideo video = locked(id);
        if (!video.missingRecordings().isEmpty()) {
            throw new BusinessRuleException(PromotionErrorCodes.SOCIAL_VIDEO_MISSING_RECORDINGS,
                    "Record every scene first");
        }
        if (video.getKind() == SocialVideoKind.LISTING) {
            publishedListing(video.getListingId());
        }
        guard(() -> {
            video.queue();
            return null;
        });
        return toView(video, lookup(video));
    }

    public VideoViews.MediaUrl videoUrl(UUID id) {
        SocialVideo video = find(id);
        if (video.getVideoKey() == null) {
            throw new NotFoundException(PromotionErrorCodes.SOCIAL_VIDEO_NOT_FOUND, "The video is not rendered yet");
        }
        return url(mediaPort.generatedFileReadUrl(video.getVideoKey()));
    }

    public VideoViews.MediaUrl coverUrl(UUID id) {
        SocialVideo video = find(id);
        if (video.getCoverKey() == null) {
            throw new NotFoundException(PromotionErrorCodes.SOCIAL_VIDEO_NOT_FOUND, "The video is not rendered yet");
        }
        return url(mediaPort.generatedFileReadUrl(video.getCoverKey()));
    }

    // ---- worker ----

    /** Gives the oldest queued video to a worker; first puts back videos whose worker went silent. */
    @Transactional
    public Optional<VideoViews.WorkerJob> claim() {
        Instant now = clock.instant();
        for (SocialVideo stale : repository.rendering()) {
            if (stale.releaseIfStale(now, STALE_AFTER)) {
                Log.warnv("Social video {0} released after its worker went silent", stale.getId());
            }
        }
        return repository.nextQueued().map(video -> {
            video.claim(now);
            List<Boolean> recorded = video.audioKeyList().stream().map(key -> !key.isEmpty()).toList();
            boolean overdub = video.getOverdubKey() != null;
            return new VideoViews.WorkerJob(video.getId(), video.getAvatar(), video.getVoice(), read(video.getSpec()),
                    video.getVoice() == SocialVideoVoice.RECORDED && !overdub ? recorded : List.of(),
                    overdub ? video.timelineSeconds() : List.of(), overdub);
        });
    }

    public byte[] workerRecording(UUID id, int index) {
        SocialVideo video = rendering(id);
        List<String> keys = video.audioKeyList();
        if (index < 0 || index >= keys.size() || keys.get(index).isEmpty()) {
            throw new NotFoundException(PromotionErrorCodes.SOCIAL_VIDEO_NOT_FOUND, "The scene has no recording");
        }
        return mediaPort.readGeneratedFile(keys.get(index), MAX_AUDIO_BYTES);
    }

    public byte[] workerOverdub(UUID id) {
        SocialVideo video = rendering(id);
        if (video.getOverdubKey() == null) {
            throw new NotFoundException(PromotionErrorCodes.SOCIAL_VIDEO_NOT_FOUND, "The video has no voice-over");
        }
        return mediaPort.readGeneratedFile(video.getOverdubKey(), MAX_OVERDUB_BYTES);
    }

    /** Only the photo the script of this video points to: the worker cannot read other media through this path. */
    public byte[] workerPhoto(UUID id, int index) {
        SocialVideo video = rendering(id);
        VideoSpec spec = read(video.getSpec());
        checkScene(spec, index);
        UUID mediaId = spec.scenes().get(index).photoMediaId();
        if (mediaId == null) {
            throw new NotFoundException(PromotionErrorCodes.SOCIAL_VIDEO_NOT_FOUND, "The scene has no photo");
        }
        return mediaPort.readPublicCopy(mediaId, "SOCIAL_VIDEO");
    }

    @Transactional
    public void workerUpload(UUID id, String part, byte[] content) {
        SocialVideo video = lockedRendering(id);
        boolean isVideo = "video".equals(part);
        if (!isVideo && !"cover".equals(part)) {
            throw new NotFoundException(PromotionErrorCodes.SOCIAL_VIDEO_NOT_FOUND, "Unknown part");
        }
        long max = isVideo ? MAX_VIDEO_BYTES : MAX_COVER_BYTES;
        if (content == null || content.length < 64 || content.length > max || !(isVideo ? isMp4(content) : isJpeg(content))) {
            throw new BusinessRuleException(PromotionErrorCodes.SOCIAL_VIDEO_INVALID_FILE, "Invalid " + part);
        }
        mediaPort.storeGeneratedFile(resultKey(video, part), content, isVideo ? "video/mp4" : "image/jpeg");
    }

    @Transactional
    public void workerRendered(UUID id, VideoRequests.Rendered request) {
        SocialVideo video = lockedRendering(id);
        String oldVideo = video.getVideoKey();
        String oldCover = video.getCoverKey();
        video.rendered(resultKey(video, "video"), resultKey(video, "cover"),
                request == null ? null : request.durationMs(),
                request == null || request.sceneSeconds() == null ? List.of() : request.sceneSeconds(), clock.instant());
        if (oldVideo != null && !oldVideo.equals(video.getVideoKey())) {
            deleteQuietly(oldVideo);
            deleteQuietly(oldCover);
        }
    }

    @Transactional
    public void workerFailed(UUID id, VideoRequests.Failed request) {
        SocialVideo video = lockedRendering(id);
        video.renderFailed(request == null ? null : request.error());
        Log.warnv("Social video {0} failed: {1}", id, video.getError());
    }

    // ---- helpers ----

    private static String resultKey(SocialVideo video, String part) {
        long run = video.getClaimedAt() == null ? 0 : video.getClaimedAt().toEpochMilli();
        return "generated/social-videos/" + video.getId() + "/" + run + (part.equals("video") ? "-video.mp4" : "-portada.jpg");
    }

    static boolean isMp4(byte[] content) {
        return content.length > 12 && content[4] == 'f' && content[5] == 't' && content[6] == 'y' && content[7] == 'p';
    }

    static boolean isJpeg(byte[] content) {
        return content.length > 3 && (content[0] & 0xff) == 0xff && (content[1] & 0xff) == 0xd8;
    }

    private SocialVideo rendering(UUID id) {
        SocialVideo video = find(id);
        if (video.getStatus() != SocialVideoStatus.RENDERING) {
            throw new InvalidStateException(PromotionErrorCodes.SOCIAL_VIDEO_INVALID_STATE, "The video is not rendering");
        }
        return video;
    }

    private SocialVideo lockedRendering(UUID id) {
        SocialVideo video = locked(id);
        if (video.getStatus() != SocialVideoStatus.RENDERING) {
            throw new InvalidStateException(PromotionErrorCodes.SOCIAL_VIDEO_INVALID_STATE, "The video is not rendering");
        }
        return video;
    }

    private ListingPromotionSnapshot lookup(SocialVideo video) {
        return video.getListingId() == null ? null : listingPort.find(video.getListingId()).orElse(null);
    }

    private ListingPromotionSnapshot publishedListing(UUID listingId) {
        ListingPromotionSnapshot listing = listingPort.find(listingId)
                .orElseThrow(() -> new NotFoundException(PromotionErrorCodes.LISTING_NOT_FOUND, "Listing not found"));
        if (!listing.isPublished()) {
            throw new InvalidStateException(PromotionErrorCodes.SOCIAL_POST_LISTING_NOT_PUBLISHED,
                    "The listing is not published");
        }
        return listing;
    }

    private SocialVideo find(UUID id) {
        return repository.findByIdOptional(id).orElseThrow(SocialVideoService::notFound);
    }

    private SocialVideo locked(UUID id) {
        return repository.findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE).orElseThrow(SocialVideoService::notFound);
    }

    private static NotFoundException notFound() {
        return new NotFoundException(PromotionErrorCodes.SOCIAL_VIDEO_NOT_FOUND, "Video not found");
    }

    private static void checkScene(VideoSpec spec, int index) {
        if (index < 0 || index >= spec.scenes().size()) {
            throw new NotFoundException(PromotionErrorCodes.SOCIAL_VIDEO_NOT_FOUND, "No such scene");
        }
    }

    private static <T> T guard(java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PromotionErrorCodes.SOCIAL_VIDEO_INVALID_STATE, exception.getMessage());
        }
    }

    private void deleteQuietly(String key) {
        if (key == null) {
            return;
        }
        try {
            mediaPort.deleteGeneratedFile(key);
        } catch (RuntimeException exception) {
            Log.warnv("Could not delete {0}: {1}", key, exception.getMessage());
        }
    }

    private static VideoViews.MediaUrl url(MediaReadUrl url) {
        return new VideoViews.MediaUrl(url.url(), url.expiresAt());
    }

    VideoViews.SocialVideo toView(SocialVideo video, ListingPromotionSnapshot listing) {
        VideoSpec spec = read(video.getSpec());
        List<String> keys = video.audioKeyList();
        List<VideoViews.Scene> scenes = new ArrayList<>();
        for (int i = 0; i < spec.scenes().size(); i++) {
            VideoSpec.Scene scene = spec.scenes().get(i);
            boolean recorded = i < keys.size() && !keys.get(i).isEmpty();
            scenes.add(new VideoViews.Scene(i, scene.type(), scene.tag(), scene.say(), scene.caption(), recorded));
        }
        Map<String, String> posts = new LinkedHashMap<>();
        for (String network : NETWORKS) {
            posts.put(network, SocialVideoScripts.postFor(spec, network));
        }
        return new VideoViews.SocialVideo(video.getId(), video.getKind(), video.getListingId(),
                listing == null ? null : listing.title(), video.getAvatar(), video.getVoice(), video.getStatus(),
                scenes, posts, video.getDurationMs(), video.getAttempts(), video.getError(), video.getRenderedAt(),
                video.getCreatedAt(), video.getCreatedBy(), video.getUpdatedAt(), video.getOverdubKey() != null,
                video.canOverdub(), video.timelineSeconds());
    }

    VideoSpec read(String json) {
        try {
            return objectMapper.readValue(json, VideoSpec.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unreadable video script", exception);
        }
    }

    String write(VideoSpec spec) {
        try {
            return objectMapper.writeValueAsString(spec);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot write the video script", exception);
        }
    }

    static Set<String> audioTypes() {
        return AUDIO_TYPES.keySet();
    }
}
