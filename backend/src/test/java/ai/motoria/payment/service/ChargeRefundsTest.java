package ai.motoria.payment.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.integration.PaymentGateway.EventType;
import ai.motoria.payment.integration.PaymentGateway.GatewayEvent;
import ai.motoria.payment.integration.PaymentGateway.RefundRequest;
import ai.motoria.payment.integration.PaymentGateway.RefundResult;
import ai.motoria.payment.repository.ChargeRepository;
import ai.motoria.payment.repository.ProviderEventRepository;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.inject.Instance;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Refunds after the audit: what was really received goes back (#6); each refund of a charge is one refund before the
 * provider (#1); a refund asked while another is in course is queued instead of refused (#4); retries have a counter, a
 * growing wait and a limit (#7).
 */
class ChargeRefundsTest {

    private static final BigDecimal FEE = new BigDecimal("15000.00");
    private static final UUID REFERENCE = UUID.randomUUID();
    /** A moment later than the clock the service reads when it decides a refund (its first attempt is due then). */
    private static final Instant NOW = Instant.now().plusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);

    private final ChargeService chargeService = new ChargeService();
    private final PaymentGateway gateway = mock(PaymentGateway.class);
    private final PaidServicePort service = mock(PaidServicePort.class);
    /** Refunds due whose transaction «committed»; the tests send them when they choose. */
    private final List<UUID> due = new ArrayList<>();
    private RefundDispatcher refunds;
    private Charge charge;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        chargeService.chargeRepository = mock(ChargeRepository.class);
        chargeService.eventRepository = mock(ProviderEventRepository.class);
        chargeService.gateways = mock(PaymentGateways.class);
        chargeService.services = mock(Instance.class);
        chargeService.paidSignal = mock(Event.class);
        chargeService.refundDue = mock(Event.class);
        doAnswer(call -> due.add(((RefundDue) call.getArgument(0)).chargeId())).when(chargeService.refundDue).fire(any());
        refunds = new RefundDispatcher(chargeService, chargeService.gateways);
        charge = Charge.open(ChargePurpose.CAR_SERVICE, REFERENCE, UUID.randomUUID(), FEE, "CRC", "Compra de servicios",
                "cybersource", NOW.plusSeconds(1800));
        charge.attachCheckout("crc:" + charge.getId(), "http://localhost/payments/" + charge.getId());
        when(chargeService.chargeRepository.lock(charge.getId())).thenReturn(Optional.of(charge));
        when(chargeService.gateways.find("cybersource")).thenReturn(Optional.of(gateway));
        when(gateway.name()).thenReturn("cybersource");
        when(gateway.refund(any())).thenReturn(new RefundResult(true, "ok"));
        when(service.purpose()).thenReturn(ChargePurpose.CAR_SERVICE);
        when(chargeService.services.iterator()).thenAnswer(invocation -> List.of(service).iterator());
        when(service.onPaid(REFERENCE, charge.getId())).thenReturn(true);
    }

    private void pay(BigDecimal amount, String currency) {
        chargeService.process("cybersource", new GatewayEvent("txn:" + UUID.randomUUID(), EventType.PAID,
                charge.getId(), "crc:" + charge.getId() + ":77", amount, currency));
    }

    private List<RefundRequest> sent() {
        ArgumentCaptor<RefundRequest> requests = ArgumentCaptor.forClass(RefundRequest.class);
        verify(gateway, org.mockito.Mockito.atLeast(0)).refund(requests.capture());
        return requests.getAllValues();
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    // ---------- #6: what was received goes back ----------

    @Test
    void aPartialApprovalGivesBackWhatWasReceivedNotTheAmountOfTheCharge() {
        pay(new BigDecimal("9000.00"), "CRC");
        assertEquals(ChargeStatus.REFUND_PENDING, charge.getStatus());
        assertAmount("9000.00", charge.currentRefund());

        assertTrue(refunds.send(charge.getId(), NOW));

        RefundRequest request = sent().get(0);
        assertAmount("9000.00", request.amount());
        assertAmount("9000.00", request.paidAmount());
        assertTrue(request.whole(), "everything that was received: the sale may be voided");
        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
        assertAmount("9000.00", charge.getRefundedTotal());
        assertEquals(0, charge.refundable().signum(), "nothing else is owed, even if the charge was for more");
    }

    @Test
    void anOverpaymentGivesBackEverythingReceived() {
        pay(new BigDecimal("20000.00"), "CRC");
        refunds.send(charge.getId(), NOW);

        assertAmount("20000.00", sent().get(0).amount());
        assertAmount("20000.00", charge.getRefundedTotal());
    }

    @Test
    void aPaymentInAnotherCurrencyGoesBackInThatCurrency() {
        pay(FEE, "USD");
        refunds.send(charge.getId(), NOW);

        assertEquals("USD", sent().get(0).currency());
        assertEquals("CRC", charge.getCurrency(), "the charge itself does not change");
    }

    @Test
    void whenTheProviderReportsNoAmountTheAmountOfTheChargeGoesBack() {
        pay(null, "CRC");
        refunds.send(charge.getId(), NOW);

        assertAmount("15000.00", sent().get(0).amount());
    }

    // ---------- #1: one refund before the provider for each refund of the charge ----------

    @Test
    void eachPartialRefundHasItsOwnKeyAndARetryKeepsIt() {
        pay(FEE, "CRC");
        when(gateway.refund(any())).thenReturn(new RefundResult(false, "later"));
        chargeService.refundPaid(charge.getId(), new BigDecimal("4000.00"), "Reserva 1 cancelada");
        refunds.send(charge.getId(), NOW);
        when(gateway.refund(any())).thenReturn(new RefundResult(true, "ok"));
        refunds.send(charge.getId(), NOW.plus(Duration.ofMinutes(10)));
        chargeService.refundPaid(charge.getId(), new BigDecimal("6000.00"), "Reserva 2 cancelada");
        refunds.send(charge.getId(), NOW.plus(Duration.ofMinutes(20)));

        List<RefundRequest> requests = sent();
        assertEquals(3, requests.size());
        assertEquals(charge.getId() + "-r1", requests.get(0).key());
        assertEquals(charge.getId() + "-r1", requests.get(1).key(), "the retry is the same refund");
        assertEquals(charge.getId() + "-r2", requests.get(2).key(), "the second refund is another one");
        assertFalse(requests.get(0).whole());
        assertFalse(requests.get(2).whole());
        assertFalse(requests.get(2).first());
        assertAmount("4000.00", requests.get(2).alreadyRefunded());
        assertAmount("10000.00", charge.getRefundedTotal());
    }

    @Test
    void onlyARefundOfEverythingPaidMayCancelTheSale() {
        pay(FEE, "CRC");
        chargeService.refundPaid(charge.getId(), "Servicio no prestado");
        refunds.send(charge.getId(), NOW);

        assertTrue(sent().get(0).whole());
    }

    // ---------- #4: a refund asked while another is in course ----------

    @Test
    void aRefundAskedWhileAnotherIsInCourseIsQueuedAndSentAfterIt() {
        pay(FEE, "CRC");
        when(gateway.refund(any())).thenReturn(new RefundResult(false, "provider down"));
        chargeService.refundPaid(charge.getId(), new BigDecimal("10000.00"), "Pedido A cancelado");
        refunds.send(charge.getId(), NOW);
        assertEquals(ChargeStatus.REFUND_PENDING, charge.getStatus());

        // The second cancellation is not refused (before: InvalidStateException, which undid the cancellation).
        chargeService.refundPaid(charge.getId(), new BigDecimal("3000.00"), "Pedido B cancelado");
        assertAmount("3000.00", charge.getRefundQueued());
        assertAmount("10000.00", charge.currentRefund());

        when(gateway.refund(any())).thenReturn(new RefundResult(true, "ok"));
        assertTrue(refunds.send(charge.getId(), NOW.plus(Duration.ofMinutes(10))));

        List<RefundRequest> requests = sent();
        assertEquals(3, requests.size());
        assertAmount("10000.00", requests.get(1).amount());
        assertAmount("3000.00", requests.get(2).amount());
        assertEquals(charge.getId() + "-r2", requests.get(2).key());
        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
        assertAmount("13000.00", charge.getRefundedTotal());
        assertEquals("Pedido B cancelado", charge.getRefundReason());
    }

    @Test
    void theQueueNeverGoesBeyondWhatWasPaid() {
        pay(FEE, "CRC");
        when(gateway.refund(any())).thenReturn(new RefundResult(false, "provider down"));
        chargeService.refundPaid(charge.getId(), new BigDecimal("10000.00"), "Pedido A cancelado");

        assertThrows(InvalidStateException.class,
                () -> chargeService.refundPaid(charge.getId(), new BigDecimal("5000.01"), "Más de lo que queda"));
        chargeService.refundPaid(charge.getId(), new BigDecimal("5000.00"), "Pedido B cancelado");
        assertThrows(InvalidStateException.class,
                () -> chargeService.refundPaid(charge.getId(), new BigDecimal("0.01"), "Ya no queda nada"));
        assertAmount("5000.00", charge.getRefundQueued());
    }

    @Test
    void askingForTheRestWhileAPartIsInCourseQueuesTheRest() {
        pay(FEE, "CRC");
        when(gateway.refund(any())).thenReturn(new RefundResult(false, "provider down"));
        chargeService.refundPaid(charge.getId(), new BigDecimal("10000.00"), "Pedido A cancelado");

        chargeService.refundPaid(charge.getId(), "Todo lo demás");
        assertAmount("5000.00", charge.getRefundQueued());
        // Asking again changes nothing: everything is already on its way back.
        chargeService.refundPaid(charge.getId(), "Otra vez");
        assertAmount("5000.00", charge.getRefundQueued());
    }

    @Test
    void theProviderIsOnlyCalledOnceTheDecisionIsCommitted() {
        pay(FEE, "CRC");
        chargeService.refundPaid(charge.getId(), "Servicio no prestado");

        // Inside the caller's transaction nothing was sent: only the event that is observed after the commit.
        verify(gateway, never()).refund(any());
        assertEquals(List.of(charge.getId()), due);
        assertEquals(ChargeStatus.REFUND_PENDING, charge.getStatus());
    }

    @Test
    void aRefusalDoesNotDoomTheTransactionOfTheCaller() throws NoSuchMethodException {
        // A module that catches the refusal (a booking or an order being cancelled) keeps its own changes.
        for (var method : List.of(ChargeService.class.getMethod("refundPaid", UUID.class, String.class),
                ChargeService.class.getMethod("refundPaid", UUID.class, BigDecimal.class, String.class))) {
            Transactional transactional = method.getAnnotation(Transactional.class);
            assertTrue(List.of(transactional.dontRollbackOn()).contains(MotoriaException.class), method.toString());
        }
        // And the refusals are of that kind, thrown before anything changes.
        assertThrows(InvalidStateException.class, () -> chargeService.refundPaid(charge.getId(), "No pagado"));
        assertEquals(ChargeStatus.PENDING, charge.getStatus());
        assertTrue(due.isEmpty());
    }

    // ---------- #7: counter, growing wait and limit ----------

    @Test
    void theWaitDoublesWithEachAttemptUpToTheMaximum() {
        assertEquals(Duration.ofMinutes(5), chargeService.refundBackoff(1));
        assertEquals(Duration.ofMinutes(10), chargeService.refundBackoff(2));
        assertEquals(Duration.ofMinutes(20), chargeService.refundBackoff(3));
        assertEquals(Duration.ofMinutes(160), chargeService.refundBackoff(6));
        assertEquals(Duration.ofHours(6), chargeService.refundBackoff(8));
        assertEquals(Duration.ofHours(6), chargeService.refundBackoff(40));
    }

    @Test
    void aRejectedRefundIsCountedAndWaitsBeforeTheNextAttempt() {
        pay(FEE, "CRC");
        when(gateway.refund(any())).thenReturn(new RefundResult(false, "rejected"));
        chargeService.refundPaid(charge.getId(), "Servicio no prestado");

        assertFalse(refunds.send(charge.getId(), NOW));
        assertEquals(1, charge.getRefundAttempts());
        assertEquals(NOW.plus(Duration.ofMinutes(5)), charge.getRefundNextAttemptAt());

        assertFalse(refunds.send(charge.getId(), NOW.plus(Duration.ofMinutes(4))), "too early");
        verify(gateway, times(1)).refund(any());

        assertFalse(refunds.send(charge.getId(), NOW.plus(Duration.ofMinutes(5))));
        assertEquals(2, charge.getRefundAttempts());
        assertEquals(NOW.plus(Duration.ofMinutes(15)), charge.getRefundNextAttemptAt(), "5 min, then 10 more");
    }

    @Test
    void aProviderErrorCountsAsAnAttemptAndKeepsTheRefundPending() {
        pay(FEE, "CRC");
        when(gateway.refund(any())).thenThrow(new IllegalStateException("CyberSource is not reachable"));
        chargeService.refundPaid(charge.getId(), "Servicio no prestado");

        assertFalse(refunds.send(charge.getId(), NOW));

        assertEquals(ChargeStatus.REFUND_PENDING, charge.getStatus());
        assertEquals(1, charge.getRefundAttempts());
    }

    @Test
    void afterTheLastAttemptTheRefundIsNoLongerSentUntilAnAdminAsksAgain() {
        chargeService.refundMaxAttempts = 3;
        pay(FEE, "CRC");
        when(gateway.refund(any())).thenReturn(new RefundResult(false, "rejected"));
        chargeService.refundPaid(charge.getId(), "Servicio no prestado");
        Instant later = NOW;
        for (int attempt = 0; attempt < 6; attempt++) {
            refunds.send(charge.getId(), later);
            later = later.plus(Duration.ofHours(7));
        }

        verify(gateway, times(3)).refund(any());
        assertEquals(3, charge.getRefundAttempts());
        assertEquals(ChargeStatus.REFUND_PENDING, charge.getStatus(), "the money is still owed");
        assertTrue(chargeService.claimRefund(charge.getId(), later).isEmpty());

        // The ADMIN asks for the refund again: the counter starts over and it is sent now.
        when(gateway.refund(any())).thenReturn(new RefundResult(true, "ok"));
        due.clear();
        chargeService.refund(charge.getId(), "Reintento manual");
        assertEquals(List.of(charge.getId()), due);
        assertTrue(refunds.send(charge.getId(), later));
        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
        assertEquals(charge.getId() + "-r1", sent().get(3).key(), "still the same refund before the provider");
    }

    /** Extra B: the staff is told in their inbox when a refund runs out of attempts, once. */
    @Test
    void theStaffIsToldWhenARefundRunsOutOfAttempts() {
        RefundAlerts alerts = new RefundAlerts();
        alerts.notifications = mock(ai.motoria.common.port.NotificationPort.class);
        UUID admin = UUID.randomUUID();
        UUID backoffice = UUID.randomUUID();
        alerts.notifyUserIds = Optional.of(List.of(admin.toString(), " " + backoffice + " ", "no-es-un-id",
                admin.toString()));
        refunds = new RefundDispatcher(chargeService, chargeService.gateways, alerts);
        chargeService.refundMaxAttempts = 2;
        pay(FEE, "CRC");
        when(gateway.refund(any())).thenReturn(new RefundResult(false, "rejected"));
        chargeService.refundPaid(charge.getId(), "Servicio no prestado");

        refunds.send(charge.getId(), NOW);
        verify(alerts.notifications, org.mockito.Mockito.never()).notify(any(), any(), any(), any(), any());

        Instant later = NOW.plus(Duration.ofHours(7));
        refunds.send(charge.getId(), later);
        refunds.send(charge.getId(), later.plus(Duration.ofHours(7)));

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        for (UUID user : List.of(admin, backoffice)) {
            verify(alerts.notifications, times(1)).notify(org.mockito.ArgumentMatchers.eq(user),
                    org.mockito.ArgumentMatchers.eq(
                            ai.motoria.common.port.NotificationPort.NotificationType.PAYMENT_REFUND_ALERT),
                    any(), body.capture(), org.mockito.ArgumentMatchers.eq("/payments"));
        }
        assertTrue(body.getValue().contains(charge.getId().toString()) && body.getValue().contains("15000.00 CRC")
                && body.getValue().contains("2 intentos"), body.getValue());
        assertEquals(ChargeStatus.REFUND_PENDING, charge.getStatus());
    }

    @Test
    void aNoticeThatFailsOrHasNoRecipientsNeverInterruptsTheRefunds() {
        RefundAlerts none = new RefundAlerts();
        none.notifications = mock(ai.motoria.common.port.NotificationPort.class);
        none.notifyUserIds = Optional.empty();
        none.exhausted(charge.getId(), 2, FEE, "CRC");
        verify(none.notifications, org.mockito.Mockito.never()).notify(any(), any(), any(), any(), any());

        RefundAlerts broken = mock(RefundAlerts.class);
        org.mockito.Mockito.doThrow(new IllegalStateException("inbox down")).when(broken)
                .exhausted(any(), org.mockito.ArgumentMatchers.anyInt(), any(), any());
        refunds = new RefundDispatcher(chargeService, chargeService.gateways, broken);
        chargeService.refundMaxAttempts = 1;
        pay(FEE, "CRC");
        when(gateway.refund(any())).thenReturn(new RefundResult(false, "rejected"));
        chargeService.refundPaid(charge.getId(), "Servicio no prestado");

        assertFalse(refunds.send(charge.getId(), NOW));

        verify(broken).exhausted(any(), org.mockito.ArgumentMatchers.anyInt(), any(), any());
    }

    @Test
    void theLastAttemptIsMarkedSoItCanBeReported() {
        chargeService.refundMaxAttempts = 2;
        pay(FEE, "CRC");
        chargeService.refundPaid(charge.getId(), "Servicio no prestado");

        assertFalse(chargeService.claimRefund(charge.getId(), NOW).orElseThrow().last());
        assertTrue(chargeService.claimRefund(charge.getId(), NOW.plus(Duration.ofHours(1))).orElseThrow().last());
    }

    @Test
    void anAcceptedRefundIsRecordedOnlyForTheRefundThatWasSent() {
        pay(FEE, "CRC");
        chargeService.refundPaid(charge.getId(), new BigDecimal("4000.00"), "Reserva cancelada");

        assertFalse(chargeService.completeRefund(charge.getId(), 2, NOW), "another refund number");
        assertEquals(ChargeStatus.REFUND_PENDING, charge.getStatus());
        assertTrue(chargeService.completeRefund(charge.getId(), 1, NOW));
        assertFalse(chargeService.completeRefund(charge.getId(), 1, NOW), "recorded once");
        assertAmount("4000.00", charge.getRefundedTotal());
    }

    @Test
    void aProviderThatConfirmsLaterIsAskedAgainButNeverReportedAsExhausted() {
        chargeService.refundMaxAttempts = 3;
        when(gateway.refundsInTransaction()).thenReturn(true);
        when(gateway.refund(any())).thenReturn(new RefundResult(false, "pending in OmniaBrain", true));
        pay(FEE, "CRC");
        chargeService.refundPaid(charge.getId(), "Servicio no prestado");
        Instant later = NOW;
        for (int attempt = 0; attempt < 6; attempt++) {
            refunds.send(charge.getId(), later);
            later = later.plus(Duration.ofHours(7));
        }

        verify(gateway, times(6)).refund(any());
        assertTrue(charge.getRefundAttempts() < 3);
        assertEquals(ChargeStatus.REFUND_PENDING, charge.getStatus());
    }

    @Test
    void aChargeWithoutAProviderReferenceDoesNotCallTheProvider() {
        Charge unpaidRef = Charge.open(ChargePurpose.CAR_SERVICE, UUID.randomUUID(), UUID.randomUUID(), FEE, "CRC",
                "Sin referencia", "cybersource", NOW.plusSeconds(60));
        when(chargeService.chargeRepository.lock(unpaidRef.getId())).thenReturn(Optional.of(unpaidRef));
        unpaidRef.requireRefund("Pago sin referencia", NOW);

        assertFalse(refunds.send(unpaidRef.getId(), NOW));

        verify(gateway, never()).refund(any());
        assertEquals(1, unpaidRef.getRefundAttempts());
    }
}
