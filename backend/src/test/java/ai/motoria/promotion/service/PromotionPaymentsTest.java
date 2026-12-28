package ai.motoria.promotion.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.promotion.domain.ListingPromotion;
import ai.motoria.promotion.domain.PromotionPlan;
import ai.motoria.promotion.domain.PromotionStatus;
import ai.motoria.promotion.repository.ListingPromotionRepository;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-promocion-redes D2: a paid placement extends the current one, features the listing and creates the drafts; a
 * listing no longer published is refunded.
 */
class PromotionPaymentsTest {

    private final ListingPromotionRepository repository = mock(ListingPromotionRepository.class);
    private final ListingPromotionPort listingPort = mock(ListingPromotionPort.class);
    private final SocialPostService socialPosts = mock(SocialPostService.class);
    private final UUID listingId = UUID.randomUUID();
    private final UUID chargeId = UUID.randomUUID();
    private PromotionPayments payments;
    private ListingPromotion promotion;

    @BeforeEach
    void setUp() {
        payments = new PromotionPayments();
        payments.promotionRepository = repository;
        payments.listingPort = listingPort;
        payments.socialPostService = socialPosts;
        promotion = ListingPromotion.awaitingPayment(listingId, UUID.randomUUID(), PromotionPlan.FEATURED_7,
                new BigDecimal("9900"), "CRC");
        promotion.attachCharge(chargeId);
        when(repository.findByIdOptional(promotion.getId(), LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(Optional.of(promotion));
    }

    @Test
    void aPaidPlacementStartsWhenTheCurrentOneEnds() {
        Instant current = Instant.now().plus(Duration.ofDays(3));
        when(listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, UUID.randomUUID(), ListingStatus.PUBLISHED, current)));

        assertTrue(payments.onPaid(promotion.getId(), chargeId));

        assertEquals(PromotionStatus.ACTIVE, promotion.getStatus());
        assertEquals(current, promotion.getStartsAt());
        assertEquals(current.plus(Duration.ofDays(7)), promotion.getEndsAt());
        verify(listingPort).featureUntil(listingId, promotion.getEndsAt());
        verify(socialPosts).createDraftsForPromotion(any(), any());
    }

    @Test
    void aListingNoLongerPublishedIsRefunded() {
        when(listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, UUID.randomUUID(), ListingStatus.SOLD, null)));

        assertFalse(payments.onPaid(promotion.getId(), chargeId));

        assertEquals(PromotionStatus.CANCELLED, promotion.getStatus());
        verify(listingPort, never()).featureUntil(any(), any());
        verify(socialPosts, never()).createDraftsForPromotion(any(), any());
    }

    @Test
    void anotherChargeDoesNotActivateThePromotion() {
        when(listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, UUID.randomUUID(), ListingStatus.PUBLISHED, null)));
        assertFalse(payments.onPaid(promotion.getId(), UUID.randomUUID()));
        assertEquals(PromotionStatus.AWAITING_PAYMENT, promotion.getStatus());
    }
}
