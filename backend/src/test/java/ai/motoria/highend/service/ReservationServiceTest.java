package ai.motoria.highend.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.ListingSegmentPort;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.highend.domain.ListingSegment;
import ai.motoria.highend.domain.Reservation;
import ai.motoria.highend.domain.ReservationStatus;
import ai.motoria.highend.domain.SegmentSettings;
import ai.motoria.highend.dto.HighEndViews;
import ai.motoria.highend.repository.ListingSegmentRepository;
import ai.motoria.highend.repository.ReservationRepository;
import ai.motoria.highend.repository.SegmentSettingsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-gama-alta-coleccion: a verified buyer reserves an approved collection listing paying the deposit in the
 * listing's currency; a second buyer cannot; the backoffice refunds through the payment module.
 */
class ReservationServiceTest {

    private final ReservationRepository reservations = mock(ReservationRepository.class);
    private final ListingSegmentRepository segments = mock(ListingSegmentRepository.class);
    private final SegmentSettingsRepository settings = mock(SegmentSettingsRepository.class);
    private final ListingSegmentPort listings = mock(ListingSegmentPort.class);
    private final ChargePort chargePort = mock(ChargePort.class);
    private final UserIdentityPort identities = mock(UserIdentityPort.class);
    private final NotificationPort notifications = mock(NotificationPort.class);
    private ReservationService service;
    private final UUID listingId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();
    private final UUID buyerId = UUID.randomUUID();
    private ListingSegment segment;

    @BeforeEach
    void setUp() {
        service = new ReservationService();
        service.reservations = reservations;
        service.segments = segments;
        service.listings = listings;
        service.chargePort = chargePort;
        SegmentService segmentService = new SegmentService();
        segmentService.settingsRepository = settings;
        service.segmentService = segmentService;
        BuyerGuard guard = new BuyerGuard();
        guard.identities = identities;
        service.buyerGuard = guard;
        HighEndNotifier notifier = new HighEndNotifier();
        notifier.notificationPort = notifications;
        service.notifier = notifier;
        when(settings.current()).thenReturn(SegmentSettings.defaults());
        when(chargePort.available()).thenReturn(true);
        segment = ListingSegment.create(listingId, sellerId);
        segment.markCollection();
        segment.reviewCollection(true, null, "bo", Instant.now());
        when(segments.findForUpdate(listingId)).thenReturn(Optional.of(segment));
        when(reservations.holding(listingId)).thenReturn(Optional.empty());
        facts("USD");
        verified(2);
    }

    private void facts(String currency) {
        when(listings.facts(listingId)).thenReturn(Optional.of(new ListingSegmentPort.Facts(listingId, sellerId,
                "PUBLISHED", "CAR", "Toyota Land Cruiser FJ40 1978", "Toyota", "Land Cruiser", "TOYOTA",
                "TOYOTA.LAND-CRUISER", null, new BigDecimal("55000"), currency, 1978, 120_000, "MOT-7001", "HEREDIA")));
    }

    private void verified(int rank) {
        when(identities.findIdentity(buyerId)).thenReturn(Optional.of(new UserIdentitySnapshot(buyerId, rank, "h", "CR")));
    }

    @Test
    void aVerifiedBuyerPaysTheDepositInTheCurrencyOfTheListing() {
        UUID chargeId = UUID.randomUUID();
        when(chargePort.open(any())).thenReturn(new ChargeSnapshot(chargeId, ChargePurpose.COLLECTION_DEPOSIT,
                UUID.randomUUID(), "PENDING", new BigDecimal("1000"), "USD", "http://pay/1", Instant.now()));

        HighEndViews.DepositCheckout checkout = service.reserve(buyerId, listingId);

        ArgumentCaptor<ChargeRequest> request = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(chargePort).open(request.capture());
        assertEquals(ChargePurpose.COLLECTION_DEPOSIT, request.getValue().purpose());
        assertEquals(new BigDecimal("1000"), request.getValue().amount());
        assertEquals("USD", request.getValue().currency());
        assertEquals(buyerId, request.getValue().payerId());
        assertEquals("http://pay/1", checkout.checkoutUrl());
        assertEquals(7, checkout.reservationDays());
    }

    @Test
    void aListingInColonesTakesFiveHundredThousandColones() {
        facts("CRC");
        when(chargePort.open(any())).thenReturn(new ChargeSnapshot(UUID.randomUUID(), ChargePurpose.COLLECTION_DEPOSIT,
                UUID.randomUUID(), "PENDING", new BigDecimal("500000"), "CRC", "http://pay/2", Instant.now()));
        service.reserve(buyerId, listingId);
        ArgumentCaptor<ChargeRequest> request = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(chargePort).open(request.capture());
        assertEquals(new BigDecimal("500000"), request.getValue().amount());
        assertEquals("CRC", request.getValue().currency());
    }

    @Test
    void anUnverifiedBuyerTheSellerOrANonCollectionListingCannotReserve() {
        verified(1);
        assertThrows(ForbiddenOperationException.class, () -> service.reserve(buyerId, listingId));
        assertThrows(BusinessRuleException.class, () -> service.reserve(sellerId, listingId));
        verified(2);
        when(segments.findForUpdate(listingId)).thenReturn(Optional.of(ListingSegment.create(listingId, sellerId)));
        assertThrows(BusinessRuleException.class, () -> service.reserve(buyerId, listingId));
        verify(chargePort, never()).open(any());
    }

    @Test
    void aReservedListingCannotBeReservedAgain() {
        Reservation other = Reservation.open(listingId, UUID.randomUUID(), sellerId, new BigDecimal("1000"), "USD", 7);
        other.markPaid(UUID.randomUUID(), Instant.now());
        when(reservations.holding(listingId)).thenReturn(Optional.of(other));
        assertThrows(InvalidStateException.class, () -> service.reserve(buyerId, listingId));
    }

    @Test
    void aPaymentForAListingAlreadyReservedIsRefundedByThePaymentModule() {
        Reservation late = Reservation.open(listingId, buyerId, sellerId, new BigDecimal("1000"), "USD", 7);
        Reservation first = Reservation.open(listingId, UUID.randomUUID(), sellerId, new BigDecimal("1000"), "USD", 7);
        first.markPaid(UUID.randomUUID(), Instant.now());
        when(reservations.findForUpdate(late.getId())).thenReturn(Optional.of(late));
        when(reservations.list(anyString(), any(Object[].class))).thenReturn(List.of(first));

        assertFalse(service.onPaid(late.getId(), UUID.randomUUID()));
        assertEquals(ReservationStatus.CANCELLED, late.getStatus());
        verify(notifications, never()).notify(any(), any(), anyString(), anyString(), any());
    }

    @Test
    void thePaidReservationHoldsTheListingAndTheBackofficeRefundsIt() {
        Reservation reservation = Reservation.open(listingId, buyerId, sellerId, new BigDecimal("1000"), "USD", 7);
        UUID charge = UUID.randomUUID();
        when(reservations.findForUpdate(reservation.getId())).thenReturn(Optional.of(reservation));
        when(reservations.list(anyString(), any(Object[].class))).thenReturn(List.of());

        assertTrue(service.onPaid(reservation.getId(), charge));
        assertEquals(ReservationStatus.ACTIVE, reservation.getStatus());
        // Depósito pagado: aviso al vendedor y al comprador.
        verify(notifications).notify(eq(sellerId), eq(NotificationType.HIGH_END_RESERVATION),
                eq("Su vehículo quedó reservado"), contains("US$1 000"), eq("/my-listings/" + listingId + "/gama-alta"));
        verify(notifications).notify(eq(buyerId), eq(NotificationType.HIGH_END_RESERVATION),
                eq("Su reserva está confirmada"), contains("«Toyota Land Cruiser FJ40 1978»"), eq("/listings/" + listingId));

        HighEndViews.Reservation refunded = service.refund(reservation.getId(),
                "El carro no coincide con el informe del especialista", "admin");
        assertEquals(ReservationStatus.REFUNDED, refunded.status());
        verify(chargePort).refundPaid(eq(charge), anyString());
        verify(notifications).notify(eq(buyerId), eq(NotificationType.HIGH_END_DEPOSIT_DECISION),
                eq("Le devolvemos su depósito de reserva"), anyString(), eq("/listings/" + listingId));
        verify(notifications).notify(eq(sellerId), eq(NotificationType.HIGH_END_DEPOSIT_DECISION),
                eq("La reserva de su vehículo terminó"), anyString(), anyString());
    }

    @Test
    void applyingTheDepositTellsTheBuyerAndTheSeller() {
        Reservation reservation = Reservation.open(listingId, buyerId, sellerId, new BigDecimal("500000"), "CRC", 7);
        reservation.markPaid(UUID.randomUUID(), Instant.now());
        when(reservations.findForUpdate(reservation.getId())).thenReturn(Optional.of(reservation));

        service.apply(reservation.getId(), "Compra cerrada en notaría", "admin");

        verify(notifications).notify(eq(buyerId), eq(NotificationType.HIGH_END_DEPOSIT_DECISION),
                eq("Su depósito se aplicó a la compra"), contains("₡500 000"), anyString());
        verify(notifications).notify(eq(sellerId), eq(NotificationType.HIGH_END_DEPOSIT_DECISION),
                eq("El depósito se aplicó a la compra"), anyString(), anyString());
        verify(chargePort, never()).refundPaid(any(), anyString());
    }

    @Test
    void aReservationWaitingForItsPaymentDoesNotBlockTheListingForOthers() {
        assertFalse(ReservationStatus.PENDING_PAYMENT.holdsTheListing(), "only a paid reservation holds it");
        assertTrue(ReservationStatus.ACTIVE.holdsTheListing());
    }

    @Test
    void aBuyerHasOneReservationWaitingForItsPaymentAtATime() {
        Reservation elsewhere = Reservation.open(UUID.randomUUID(), buyerId, UUID.randomUUID(), new BigDecimal("1000"),
                "USD", 7);
        when(reservations.pendingOf(buyerId)).thenReturn(List.of(elsewhere));

        InvalidStateException error = assertThrows(InvalidStateException.class, () -> service.reserve(buyerId, listingId));

        assertEquals(ai.motoria.highend.exception.HighEndErrorCodes.HIGH_END_PENDING_RESERVATION, error.getCode());
        verify(chargePort, never()).open(any());
    }

    @Test
    void comingBackToPayTheSameListingReturnsTheSameCheckout() {
        Reservation pending = Reservation.open(listingId, buyerId, sellerId, new BigDecimal("1000"), "USD", 7);
        UUID chargeId = UUID.randomUUID();
        pending.attachCharge(chargeId);
        when(reservations.pendingOf(buyerId)).thenReturn(List.of(pending));
        when(chargePort.find(chargeId)).thenReturn(Optional.of(new ChargeSnapshot(chargeId,
                ChargePurpose.COLLECTION_DEPOSIT, pending.getId(), "PENDING", new BigDecimal("1000"), "USD",
                "http://pay/same", Instant.now())));

        assertEquals("http://pay/same", service.reserve(buyerId, listingId).checkoutUrl());
        verify(chargePort, never()).open(any());
    }

    @Test
    void aReservationLeftUnpaidKeepsTheBuyerOutForAWhile() {
        when(reservations.pendingOf(buyerId)).thenReturn(List.of());
        when(reservations.unpaidSince(eq(buyerId), any())).thenReturn(1L);

        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.reserve(buyerId, listingId));

        assertEquals(ai.motoria.highend.exception.HighEndErrorCodes.HIGH_END_RESERVATION_COOLDOWN, error.getCode());
        ArgumentCaptor<Instant> since = ArgumentCaptor.forClass(Instant.class);
        verify(reservations).unpaidSince(eq(buyerId), since.capture());
        assertTrue(since.getValue().isBefore(Instant.now().minusSeconds(5 * 3600)), "six hours by default");
        verify(chargePort, never()).open(any());
    }

    @Test
    void aPaymentTakesTheLockOfTheListingBeforeDecidingAndAnOutbidBuyerIsNotPenalized() {
        Reservation late = Reservation.open(listingId, buyerId, sellerId, new BigDecimal("1000"), "USD", 7);
        Reservation first = Reservation.open(listingId, UUID.randomUUID(), sellerId, new BigDecimal("1000"), "USD", 7);
        first.markPaid(UUID.randomUUID(), Instant.now());
        when(reservations.findForUpdate(late.getId())).thenReturn(Optional.of(late));
        when(reservations.list(anyString(), any(Object[].class))).thenReturn(List.of(first));

        assertFalse(service.onPaid(late.getId(), UUID.randomUUID()));

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(segments, reservations);
        order.verify(segments).findForUpdate(listingId);
        order.verify(reservations).list(anyString(), any(Object[].class));
        assertTrue(late.getPaidAt() != null, "it paid: it does not count as left unpaid for the cooldown");
    }
}
