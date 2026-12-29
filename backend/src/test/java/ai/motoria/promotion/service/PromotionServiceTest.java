package ai.motoria.promotion.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.promotion.domain.PromotionPlan;
import ai.motoria.promotion.domain.PromotionStatus;
import ai.motoria.promotion.dto.PromotionRequests;
import ai.motoria.promotion.dto.PromotionViews;
import ai.motoria.promotion.repository.ListingPromotionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-promocion-redes D2: the seller pays the configured fee for a published listing of their own.
 */
class PromotionServiceTest {

    private final ListingPromotionRepository repository = mock(ListingPromotionRepository.class);
    private final ListingPromotionPort listingPort = mock(ListingPromotionPort.class);
    private final ChargePort chargePort = mock(ChargePort.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID sellerId = UUID.randomUUID();
    private final UUID listingId = UUID.randomUUID();
    private PromotionService service;

    @BeforeEach
    void setUp() {
        service = new PromotionService();
        service.promotionRepository = repository;
        service.listingPort = listingPort;
        service.chargePort = chargePort;
        service.currentUser = currentUser;
        service.settings = PromotionFixtures.settings();
        when(currentUser.id()).thenReturn(sellerId);
        when(chargePort.available(ChargePurpose.PROMOTION)).thenReturn(true);
        when(listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, sellerId, ListingStatus.PUBLISHED, null)));
        when(chargePort.open(any())).thenAnswer(call -> {
            ChargeRequest request = call.getArgument(0);
            return new ChargeSnapshot(UUID.randomUUID(), request.purpose(), request.referenceId(), "OPEN",
                    request.amount(), request.currency(), "https://pay/x", null);
        });
    }

    @Test
    void onlyPlansWithAFeeAreOffered() {
        PromotionViews.Options options = service.options();
        assertTrue(options.available());
        assertEquals(List.of(PromotionPlan.FEATURED_7), options.plans().stream().map(PromotionViews.PlanOption::plan).toList());

        when(chargePort.available(ChargePurpose.PROMOTION)).thenReturn(false);
        assertFalse(service.options().available());
    }

    @Test
    void theSellerPaysTheConfiguredFee() {
        PromotionViews.Promotion view = service.create(listingId,
                new PromotionRequests.CreatePromotion(PromotionPlan.FEATURED_7, new BigDecimal("9900.00")));

        assertEquals(PromotionStatus.AWAITING_PAYMENT, view.status());
        assertEquals("https://pay/x", view.checkoutUrl());
        ArgumentCaptor<ChargeRequest> captor = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(chargePort).open(captor.capture());
        assertEquals(ChargePurpose.PROMOTION, captor.getValue().purpose());
        assertEquals(new BigDecimal("9900"), captor.getValue().amount());
        assertEquals(sellerId, captor.getValue().payerId());
    }

    @Test
    void aStaleFeeOrAPlanWithoutFeeIsRefused() {
        assertThrows(BusinessRuleException.class, () -> service.create(listingId,
                new PromotionRequests.CreatePromotion(PromotionPlan.FEATURED_7, new BigDecimal("5000"))));
        assertThrows(BusinessRuleException.class, () -> service.create(listingId,
                new PromotionRequests.CreatePromotion(PromotionPlan.FEATURED_15, new BigDecimal("16900"))));
        verify(chargePort, never()).open(any());
    }

    @Test
    void onlyTheOwnerOfAPublishedListingCanFeatureIt() {
        when(currentUser.id()).thenReturn(UUID.randomUUID());
        assertThrows(ForbiddenOperationException.class, () -> service.create(listingId,
                new PromotionRequests.CreatePromotion(PromotionPlan.FEATURED_7, new BigDecimal("9900"))));

        when(currentUser.id()).thenReturn(sellerId);
        when(listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, sellerId, ListingStatus.DRAFT, null)));
        assertThrows(InvalidStateException.class, () -> service.create(listingId,
                new PromotionRequests.CreatePromotion(PromotionPlan.FEATURED_7, new BigDecimal("9900"))));
        verify(chargePort, never()).open(any());
    }
}
