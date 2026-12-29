package ai.motoria.promotion.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.port.ListingPromotionSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.promotion.domain.ListingPromotion;
import ai.motoria.promotion.domain.PromotionPlan;
import ai.motoria.promotion.dto.PromotionRequests;
import ai.motoria.promotion.dto.PromotionViews;
import ai.motoria.promotion.exception.PromotionErrorCodes;
import ai.motoria.promotion.repository.ListingPromotionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Featured placement bought by the seller (add-promocion-redes, design D2): the fee comes from configuration, the
 * promotion waits for its charge and is activated by {@link PromotionPayments}.
 */
@ApplicationScoped
public class PromotionService {

    @Inject
    ListingPromotionRepository promotionRepository;

    @Inject
    ListingPromotionPort listingPort;

    @Inject
    ChargePort chargePort;

    @Inject
    PromotionSettings settings;

    @Inject
    CurrentUser currentUser;

    public PromotionViews.Options options() {
        List<PromotionViews.PlanOption> plans = Arrays.stream(PromotionPlan.values())
                .flatMap(plan -> settings.fee(plan).stream()
                        .map(fee -> new PromotionViews.PlanOption(plan, plan.days(), fee)))
                .toList();
        boolean available = chargePort.available(ChargePurpose.PROMOTION) && !plans.isEmpty();
        return new PromotionViews.Options(available, settings.currency(), available ? plans : List.of(),
                settings.networks());
    }

    @Audited
    @Transactional
    public PromotionViews.Promotion create(UUID listingId, PromotionRequests.CreatePromotion request) {
        BigDecimal fee = settings.fee(request.plan())
                .orElseThrow(() -> new BusinessRuleException(PromotionErrorCodes.PROMOTION_NOT_AVAILABLE,
                        "This plan is not available"));
        if (request.acceptedFee().compareTo(fee) != 0) {
            throw new BusinessRuleException(PromotionErrorCodes.PROMOTION_FEE_MISMATCH,
                    "The accepted fee does not match the current fee");
        }
        UUID sellerId = currentUser.id();
        ListingPromotionSnapshot listing = ownedListing(listingId, sellerId);
        if (!listing.isPublished()) {
            throw new InvalidStateException(PromotionErrorCodes.PROMOTION_LISTING_NOT_PUBLISHED,
                    "Only a published listing can be featured");
        }
        if (promotionRepository.existsAwaitingPayment(listingId)) {
            throw new InvalidStateException(PromotionErrorCodes.PROMOTION_ALREADY_PENDING,
                    "A promotion of this listing is already waiting for payment");
        }
        if (!chargePort.available(ChargePurpose.PROMOTION)) {
            throw new BusinessRuleException(PromotionErrorCodes.PROMOTION_NOT_AVAILABLE,
                    "This option is not available until online payment is enabled");
        }
        ListingPromotion promotion = ListingPromotion.awaitingPayment(listingId, sellerId, request.plan(), fee,
                settings.currency());
        try {
            promotionRepository.persistAndFlush(promotion);
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(PromotionErrorCodes.PROMOTION_ALREADY_PENDING,
                        "A promotion of this listing is already waiting for payment");
            }
            throw exception;
        }
        ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.PROMOTION, promotion.getId(), sellerId,
                fee, settings.currency(), "Destacado " + request.plan().days() + " días"));
        promotion.attachCharge(charge.id());
        return toView(promotion, charge.checkoutUrl());
    }

    public List<PromotionViews.Promotion> listForListing(UUID listingId) {
        ownedListing(listingId, currentUser.id());
        return promotionRepository.listByListing(listingId).stream().map(promotion -> toView(promotion, null)).toList();
    }

    private ListingPromotionSnapshot ownedListing(UUID listingId, UUID sellerId) {
        ListingPromotionSnapshot listing = listingPort.find(listingId)
                .orElseThrow(() -> new NotFoundException(PromotionErrorCodes.LISTING_NOT_FOUND, "Listing not found"));
        if (!listing.sellerId().equals(sellerId)) {
            throw new ForbiddenOperationException(PromotionErrorCodes.NOT_LISTING_OWNER, "The listing is not yours");
        }
        return listing;
    }

    static PromotionViews.Promotion toView(ListingPromotion promotion, String checkoutUrl) {
        return new PromotionViews.Promotion(promotion.getId(), promotion.getListingId(), promotion.getPlan(),
                promotion.getDays(), promotion.getStatus(), promotion.getFee(), promotion.getCurrency(),
                promotion.getStartsAt(), promotion.getEndsAt(), promotion.getCreatedAt(), promotion.getChargeId(),
                checkoutUrl, promotion.getSource());
    }
}
