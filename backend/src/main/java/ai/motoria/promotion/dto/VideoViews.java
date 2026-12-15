package ai.motoria.promotion.dto;

import ai.motoria.promotion.domain.SocialVideoAvatar;
import ai.motoria.promotion.domain.SocialVideoKind;
import ai.motoria.promotion.domain.SocialVideoStatus;
import ai.motoria.promotion.domain.SocialVideoVoice;
import ai.motoria.promotion.domain.VideoSpec;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Responses about the videos for the social networks (add-videos-redes).
 */
public final class VideoViews {

    private VideoViews() {
    }

    /**
     * @param scenes the script; {@code recorded} says which scenes already have the voice of a person
     * @param posts  suggested publication text per network (TIKTOK, INSTAGRAM, FACEBOOK, YOUTUBE)
     */
    public record SocialVideo(UUID id, SocialVideoKind kind, UUID listingId, String listingTitle,
                              SocialVideoAvatar avatar, SocialVideoVoice voice, SocialVideoStatus status,
                              List<Scene> scenes, Map<String, String> posts, Integer durationMs, int attempts,
                              String error, Instant renderedAt, Instant createdAt, String createdBy,
                              Instant updatedAt, boolean overdubbed, boolean canOverdub, List<Double> timeline) {
    }

    public record Scene(int index, String type, String tag, String say, String caption, boolean recorded) {
    }

    public record MediaUrl(String url, Instant expiresAt) {
    }

    /** What a worker needs to render a video it has just taken. */
    public record WorkerJob(UUID id, SocialVideoAvatar avatar, SocialVideoVoice voice, VideoSpec spec,
                            List<Boolean> recorded, List<Double> timeline, boolean overdub) {
    }
}
