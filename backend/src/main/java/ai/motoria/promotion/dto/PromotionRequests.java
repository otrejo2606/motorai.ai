package ai.motoria.promotion.dto;

import ai.motoria.promotion.domain.PromotionPlan;
import ai.motoria.promotion.domain.SocialNetwork;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Requests of the promotion module (add-promocion-redes).
 */
public final class PromotionRequests {

    private PromotionRequests() {
    }

    /**
     * @param acceptedFee the fee the seller saw; compared with the configured one
     */
    public record CreatePromotion(@NotNull PromotionPlan plan, @NotNull @DecimalMin("0.01") BigDecimal acceptedFee) {
    }

    public record CreateSocialPost(@NotNull UUID listingId, @NotNull SocialNetwork network) {
    }

    public record EditCaption(@NotBlank @Size(max = 2200) String caption) {
    }

    public record Reject(@NotBlank @Size(max = 300) String reason) {
    }

    public record MarkPublished(@NotBlank @Size(max = 500) String externalUrl) {
    }

    /** add-captacion-mercado D7: use a free featured credit on a published listing. */
    public record RedeemCredit(@NotNull UUID creditId) {
    }

    public record CreateRoundup(@NotNull ai.motoria.promotion.domain.RoundupTheme theme, @NotNull SocialNetwork network) {
    }
}
