package ai.motoria.promotion.dto;

import ai.motoria.promotion.domain.PromotionSource;
import ai.motoria.promotion.domain.PromotionPlan;
import ai.motoria.promotion.domain.PromotionStatus;
import ai.motoria.promotion.domain.SocialAspect;
import ai.motoria.promotion.domain.SocialNetwork;
import ai.motoria.promotion.domain.SocialPostStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Responses of the promotion module (add-promocion-redes).
 */
public final class PromotionViews {

    private PromotionViews() {
    }

    /**
     * @param available false without a payment provider or without any plan fee configured
     */
    public record Options(boolean available, String currency, List<PlanOption> plans, List<SocialNetwork> socialNetworks) {
    }

    public record PlanOption(PromotionPlan plan, int days, BigDecimal fee) {
    }

    /**
     * @param checkoutUrl only in the response that opens the charge
     */
    public record Promotion(UUID id, UUID listingId, PromotionPlan plan, int days, PromotionStatus status, BigDecimal fee,
                            String currency, Instant startsAt, Instant endsAt, Instant createdAt, UUID chargeId,
                            String checkoutUrl, PromotionSource source) {
    }

    /**
     * @param publisher {@code manual}, {@code meta} or {@code tiktok}: how this network publishes now
     */
    public record SocialPost(UUID id, UUID listingId, String listingTitle, UUID promotionId, SocialNetwork network,
                             SocialPostStatus status, String caption, List<String> imageUrls, SocialAspect aspect,
                             String publisher, String externalId, String externalUrl, String error,
                             String rejectionReason, Instant createdAt, String createdBy, String reviewedBy,
                             Instant reviewedAt, Instant publishedAt, String kind, String theme,
                             List<UUID> listingIds) {
    }

    /** add-captacion-mercado D7: free featured days to use on any published listing. */
    public record Credit(UUID id, int days, PromotionSource source, String status, Instant expiresAt,
                         Instant createdAt) {
    }
}
