package ai.motoria.promotion.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A vertical video for the social networks (add-videos-redes). The script ({@code spec}) and the recording of each
 * scene are prepared in the backoffice; a worker renders the MP4. Changing the text of a scene drops its recording, so
 * a video never says something other than what its script shows.
 */
@Entity
@Table(name = "social_video", schema = "promotion")
public class SocialVideo extends AuditableEntity {

    public static final int MAX_ATTEMPTS = 3;
    private static final int MAX_ERROR = 500;
    private static final Set<SocialVideoStatus> EDITABLE =
            EnumSet.of(SocialVideoStatus.DRAFT, SocialVideoStatus.READY, SocialVideoStatus.FAILED);

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20)
    private SocialVideoKind kind;

    @Column(name = "listing_id")
    private UUID listingId;

    @Enumerated(EnumType.STRING)
    @Column(name = "avatar", nullable = false, length = 20)
    private SocialVideoAvatar avatar;

    @Enumerated(EnumType.STRING)
    @Column(name = "voice", nullable = false, length = 20)
    private SocialVideoVoice voice;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SocialVideoStatus status;

    @Column(name = "spec", nullable = false)
    private String spec;

    /** Storage key of the recording of each scene, one line per scene; an empty line when not recorded. */
    @Column(name = "audio_keys")
    private String audioKeys;

    @Column(name = "video_key", length = 300)
    private String videoKey;

    @Column(name = "cover_key", length = 300)
    private String coverKey;

    @Column(name = "duration_ms")
    private Integer durationMs;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    @Column(name = "rendered_at")
    private Instant renderedAt;

    @Column(name = "error", length = MAX_ERROR)
    private String error;

    /** Seconds of each scene in the last rendered video, comma separated; the timeline a voice-over follows. */
    @Column(name = "timeline", length = 400)
    private String timeline;

    /** One-take recording made while watching the rendered video; replaces the voice of every scene. */
    @Column(name = "overdub_key", length = 300)
    private String overdubKey;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected SocialVideo() {
    }

    public static SocialVideo draft(SocialVideoKind kind, UUID listingId, SocialVideoAvatar avatar,
                                    SocialVideoVoice voice, String specJson, int sceneCount) {
        if ((kind == SocialVideoKind.LISTING) != (listingId != null)) {
            throw new IllegalArgumentException("A listing video needs a listing, and only it");
        }
        if (sceneCount < 1) {
            throw new IllegalArgumentException("A video needs scenes");
        }
        SocialVideo video = new SocialVideo();
        video.id = UUID.randomUUID();
        video.kind = Objects.requireNonNull(kind);
        video.listingId = listingId;
        video.avatar = Objects.requireNonNull(avatar);
        video.voice = Objects.requireNonNull(voice);
        video.status = SocialVideoStatus.DRAFT;
        video.spec = Objects.requireNonNull(specJson);
        video.audioKeys = "\n".repeat(sceneCount - 1);
        return video;
    }

    public boolean isEditable() {
        return EDITABLE.contains(status);
    }

    /** New text for a scene: its recording no longer matches and is dropped. A finished video goes back to draft. */
    public String editScene(int index, String newSpecJson) {
        requireEditable();
        List<String> keys = audioKeyList();
        checkIndex(index, keys.size());
        String dropped = keys.get(index);
        keys.set(index, "");
        audioKeys = String.join("\n", keys);
        spec = Objects.requireNonNull(newSpecJson);
        backToDraft();
        return dropped.isEmpty() ? null : dropped;
    }

    public void changeVoice(SocialVideoAvatar newAvatar, SocialVideoVoice newVoice) {
        requireEditable();
        avatar = Objects.requireNonNull(newAvatar);
        voice = Objects.requireNonNull(newVoice);
        backToDraft();
    }

    /** Stores the recording of a scene; returns the key it replaces, if any. */
    public String recordScene(int index, String key) {
        requireEditable();
        if (voice != SocialVideoVoice.RECORDED) {
            throw new IllegalStateException("This video does not use a recorded voice");
        }
        List<String> keys = audioKeyList();
        checkIndex(index, keys.size());
        String previous = keys.get(index);
        keys.set(index, Objects.requireNonNull(key));
        audioKeys = String.join("\n", keys);
        backToDraft();
        return previous.isEmpty() || previous.equals(key) ? null : previous;
    }

    /**
     * Stores a voice recorded over the finished video and queues it again with the same timeline. Returns the
     * voice-over it replaces, if any.
     */
    public String overdub(String key) {
        requireEditable();
        if (!canOverdub()) {
            throw new IllegalStateException("Render the video once before recording over it");
        }
        String previous = overdubKey;
        overdubKey = Objects.requireNonNull(key);
        queue();
        return previous == null || previous.equals(key) ? null : previous;
    }

    /** Back to the voice of each scene; returns the dropped voice-over. */
    public String dropOverdub() {
        requireEditable();
        String previous = overdubKey;
        if (previous != null) {
            overdubKey = null;
            backToDraft();
        }
        return previous;
    }

    /** A voice-over needs the timeline of a rendered video. */
    public boolean canOverdub() {
        return timeline != null && !timeline.isBlank() && videoKey != null;
    }

    public List<Double> timelineSeconds() {
        if (timeline == null || timeline.isBlank()) {
            return List.of();
        }
        return Arrays.stream(timeline.split(",")).map(Double::valueOf).toList();
    }

    public List<Integer> missingRecordings() {
        if (voice != SocialVideoVoice.RECORDED || overdubKey != null) {
            return List.of();
        }
        List<String> keys = audioKeyList();
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i).isEmpty()) {
                missing.add(i);
            }
        }
        return missing;
    }

    public void queue() {
        requireEditable();
        if (!missingRecordings().isEmpty()) {
            throw new IllegalStateException("Some scenes are not recorded");
        }
        status = SocialVideoStatus.QUEUED;
        attempts = 0;
        error = null;
    }

    public void claim(Instant now) {
        requireStatus(SocialVideoStatus.QUEUED);
        status = SocialVideoStatus.RENDERING;
        attempts++;
        claimedAt = now;
    }

    public void rendered(String newVideoKey, String newCoverKey, Integer newDurationMs, Instant now) {
        rendered(newVideoKey, newCoverKey, newDurationMs, List.of(), now);
    }

    /** The worker also reports how long each scene lasted, so a voice can be recorded over this exact video. */
    public void rendered(String newVideoKey, String newCoverKey, Integer newDurationMs, List<Double> sceneSeconds,
                         Instant now) {
        requireStatus(SocialVideoStatus.RENDERING);
        if (sceneSeconds != null && sceneSeconds.size() == audioKeyList().size()
                && sceneSeconds.stream().allMatch(s -> s != null && s >= 0.5 && s <= 120)) {
            timeline = String.join(",", sceneSeconds.stream()
                    .map(s -> String.valueOf(Math.round(s * 1000) / 1000.0)).toList());
        } else if (overdubKey == null) {
            timeline = null;
        }
        videoKey = Objects.requireNonNull(newVideoKey);
        coverKey = Objects.requireNonNull(newCoverKey);
        durationMs = newDurationMs;
        renderedAt = now;
        status = SocialVideoStatus.READY;
        error = null;
    }

    public void renderFailed(String message) {
        requireStatus(SocialVideoStatus.RENDERING);
        status = SocialVideoStatus.FAILED;
        error = limit(message == null || message.isBlank() ? "render failed" : message.strip());
    }

    /** A worker that took the video and went silent: queue it again, or fail it after {@link #MAX_ATTEMPTS}. */
    public boolean releaseIfStale(Instant now, Duration timeout) {
        if (status != SocialVideoStatus.RENDERING || claimedAt == null || claimedAt.plus(timeout).isAfter(now)) {
            return false;
        }
        if (attempts >= MAX_ATTEMPTS) {
            status = SocialVideoStatus.FAILED;
            error = "The worker did not finish the video";
        } else {
            status = SocialVideoStatus.QUEUED;
        }
        return true;
    }

    public List<String> audioKeyList() {
        return new ArrayList<>(Arrays.asList((audioKeys == null ? "" : audioKeys).split("\n", -1)));
    }

    private void backToDraft() {
        if (status != SocialVideoStatus.DRAFT) {
            status = SocialVideoStatus.DRAFT;
            error = null;
        }
    }

    private void requireEditable() {
        if (!isEditable()) {
            throw new IllegalStateException("The video cannot change while it is " + status);
        }
    }

    private void requireStatus(SocialVideoStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Expected " + expected + " but the video is " + status);
        }
    }

    private static void checkIndex(int index, int size) {
        if (index < 0 || index >= size) {
            throw new IllegalArgumentException("No such scene");
        }
    }

    private static String limit(String value) {
        return value.length() <= MAX_ERROR ? value : value.substring(0, MAX_ERROR);
    }

    public UUID getId() {
        return id;
    }

    public SocialVideoKind getKind() {
        return kind;
    }

    public UUID getListingId() {
        return listingId;
    }

    public SocialVideoAvatar getAvatar() {
        return avatar;
    }

    public SocialVideoVoice getVoice() {
        return voice;
    }

    public SocialVideoStatus getStatus() {
        return status;
    }

    public String getSpec() {
        return spec;
    }

    public String getVideoKey() {
        return videoKey;
    }

    public String getCoverKey() {
        return coverKey;
    }

    public Integer getDurationMs() {
        return durationMs;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getClaimedAt() {
        return claimedAt;
    }

    public Instant getRenderedAt() {
        return renderedAt;
    }

    public String getError() {
        return error;
    }

    public String getOverdubKey() {
        return overdubKey;
    }
}
