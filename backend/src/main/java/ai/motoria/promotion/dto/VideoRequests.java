package ai.motoria.promotion.dto;

import ai.motoria.promotion.domain.SocialVideoAvatar;
import ai.motoria.promotion.domain.SocialVideoKind;
import ai.motoria.promotion.domain.SocialVideoVoice;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Requests about the videos for the social networks (add-videos-redes).
 */
public final class VideoRequests {

    private VideoRequests() {
    }

    /** {@code listingId} only for a LISTING video. */
    public record Create(@NotNull SocialVideoKind kind, UUID listingId, @NotNull SocialVideoAvatar avatar,
                         @NotNull SocialVideoVoice voice) {
    }

    public record EditScene(@NotBlank @Size(max = 400) String say, @NotBlank @Size(max = 120) String caption) {
    }

    public record ChangeVoice(@NotNull SocialVideoAvatar avatar, @NotNull SocialVideoVoice voice) {
    }

    public record Rendered(@PositiveOrZero Integer durationMs) {
    }

    public record Failed(@Size(max = 500) String error) {
    }
}
