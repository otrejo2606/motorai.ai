package ai.motoria.promotion.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.port.ListingPromotionSnapshot;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.promotion.domain.ListingPromotion;
import ai.motoria.promotion.repository.ListingPromotionRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Payment of a featured placement (add-promocion-redes, design D2). Paid: the placement starts now or when the current
 * one ends, the listing is featured until the new end and the social drafts are created. If the listing is no longer
 * published, the payment module refunds the charge.
 */
@ApplicationScoped
public class PromotionPayments implements PaidServicePort {

    @Inject
    ListingPromotionRepository promotionRepository;

    @Inject
    ListingPromotionPort listingPort;

    @Inject
    SocialPostService socialPostService;

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.PROMOTION;
    }

    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        ListingPromotion promotion = promotionRepository.findByIdOptional(referenceId, LockModeType.PESSIMISTIC_WRITE)
                .orElse(null);
        if (promotion == null) {
            return false;
        }
        Optional<ListingPromotionSnapshot> listing = listingPort.find(promotion.getListingId());
        if (listing.isEmpty() || !listing.get().isPublished()) {
            promotion.cancelUnpaid(chargeId);
            Log.infov("promotion.paid.listing-unavailable promotion={0}", referenceId);
            return false;
        }
        Instant now = Instant.now();
        Instant current = listing.get().featuredUntil();
        Instant from = current != null && current.isAfter(now) ? current : now;
        if (!promotion.activate(chargeId, from)) {
            return false;
        }
        listingPort.featureUntil(promotion.getListingId(), promotion.getEndsAt());
        socialPostService.createDraftsForPromotion(promotion.getId(), listing.get());
        Log.infov("promotion.paid promotion={0} listing={1} until={2}", referenceId, promotion.getListingId(),
                promotion.getEndsAt());
        return true;
    }

    @Override
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        promotionRepository.findByIdOptional(referenceId, LockModeType.PESSIMISTIC_WRITE)
                .ifPresent(promotion -> promotion.cancelUnpaid(chargeId));
    }
}
