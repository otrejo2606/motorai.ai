package ai.motoria.payment;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
import ai.motoria.payment.domain.ProviderEvent;
import ai.motoria.payment.domain.ProviderEventOutcome;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.integration.PaymentGateway.EventType;
import ai.motoria.payment.integration.PaymentGateway.GatewayEvent;
import ai.motoria.payment.repository.ChargeRepository;
import ai.motoria.payment.repository.ProviderEventRepository;
import ai.motoria.payment.service.ChargeService;
import ai.motoria.payment.service.PaymentGateways;
import jakarta.enterprise.inject.Instance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-cobros-motoria: the rules that keep Motoria from delivering an unpaid service or keeping money it should return.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChargeServiceTest {

    private static final BigDecimal FEE = new BigDecimal("15000.00");
    private static final UUID REFERENCE = UUID.randomUUID();

    @Mock
    ChargeRepository chargeRepository;

    @Mock
    ProviderEventRepository eventRepository;

    @Mock
    PaymentGateways gateways;

    @Mock
    PaymentGateway gateway;

    @Mock
    PaidServicePort service;

    @Mock
    Instance<PaidServicePort> services;

    @Mock
    jakarta.enterprise.event.Event<ai.motoria.common.signal.ChargePaidSignal> paidSignal;

    @Mock
    jakarta.enterprise.event.Event<ai.motoria.payment.service.RefundDue> refundDue;

    @InjectMocks
    ChargeService chargeService;

    /** Sends the refunds as it does once the transaction commits (the mocked event calls it at once). */
    private ai.motoria.payment.service.RefundDispatcher refunds;

    private Charge charge;

    @BeforeEach
    void setUp() {
        charge = Charge.open(ChargePurpose.INSPECTION, REFERENCE, UUID.randomUUID(), FEE, "CRC", "Certificación BCD123",
                "sandbox", Instant.now().plusSeconds(1800));
        charge.attachCheckout("sbx_" + charge.getId(), "http://localhost/payments/" + charge.getId());
        when(chargeRepository.lock(charge.getId())).thenReturn(Optional.of(charge));
        when(gateways.find("sandbox")).thenReturn(Optional.of(gateway));
        when(gateway.name()).thenReturn("sandbox");
        when(gateway.refund(any())).thenReturn(new PaymentGateway.RefundResult(true, "ok"));
        refunds = new ai.motoria.payment.service.RefundDispatcher(chargeService, gateways);
        org.mockito.Mockito.doAnswer(call -> {
            ai.motoria.payment.service.RefundDue due = call.getArgument(0);
            refunds.send(due.chargeId(), Instant.now());
            return null;
        }).when(refundDue).fire(any());
        when(service.purpose()).thenReturn(ChargePurpose.INSPECTION);
        when(services.iterator()).thenAnswer(invocation -> List.of(service).iterator());
        when(service.onPaid(REFERENCE, charge.getId())).thenReturn(true);
    }

    private GatewayEvent paid(String eventId, BigDecimal amount, String currency) {
        return new GatewayEvent(eventId, EventType.PAID, charge.getId(), charge.getProviderRef(), amount, currency);
    }

    private ProviderEventOutcome recordedOutcome() {
        ArgumentCaptor<ProviderEvent> captor = ArgumentCaptor.forClass(ProviderEvent.class);
        verify(eventRepository).persist(captor.capture());
        return captor.getValue().getOutcome();
    }

    @Test
    void anExactPaymentUnlocksTheService() {
        Optional<ProviderEventOutcome> outcome = chargeService.process("sandbox", paid("e1", FEE, "CRC"));

        assertEquals(Optional.of(ProviderEventOutcome.PAID), outcome);
        assertEquals(ChargeStatus.PAID, charge.getStatus());
        verify(service).onPaid(REFERENCE, charge.getId());
        assertEquals(ProviderEventOutcome.PAID, recordedOutcome());
    }

    @Test
    void aRepeatedEventIsProcessedOnce() {
        when(eventRepository.exists("sandbox", "e1")).thenReturn(true);

        assertTrue(chargeService.process("sandbox", paid("e1", FEE, "CRC")).isEmpty());
        assertEquals(ChargeStatus.PENDING, charge.getStatus());
        verify(service, never()).onPaid(any(), any());
    }

    @Test
    void anotherAmountNeverPaysTheChargeAndIsReturned() {
        Optional<ProviderEventOutcome> outcome = chargeService.process("sandbox", paid("e1", new BigDecimal("1.00"), "CRC"));

        assertEquals(Optional.of(ProviderEventOutcome.AMOUNT_MISMATCH_REFUND), outcome);
        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
        verify(service, never()).onPaid(any(), any());
        verify(service).onUnpaid(REFERENCE, charge.getId());
    }

    @Test
    void anotherCurrencyNeverPaysTheCharge() {
        chargeService.process("sandbox", paid("e1", FEE, "USD"));

        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
        verify(service, never()).onPaid(any(), any());
    }

    @Test
    void aLatePaymentIsReturnedAndDeliversNothing() {
        charge.expire(Instant.now());

        Optional<ProviderEventOutcome> outcome = chargeService.process("sandbox", paid("e1", FEE, "CRC"));

        assertEquals(Optional.of(ProviderEventOutcome.LATE_PAYMENT_REFUND), outcome);
        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
        verify(service, never()).onPaid(any(), any());
    }

    @Test
    void aServiceThatCanNoLongerBeDeliveredIsReturned() {
        when(service.onPaid(REFERENCE, charge.getId())).thenReturn(false);

        Optional<ProviderEventOutcome> outcome = chargeService.process("sandbox", paid("e1", FEE, "CRC"));

        assertEquals(Optional.of(ProviderEventOutcome.SERVICE_UNAVAILABLE_REFUND), outcome);
        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
    }

    @Test
    void aDeclinedPaymentReleasesTheRequest() {
        chargeService.process("sandbox",
                new GatewayEvent("e1", EventType.FAILED, charge.getId(), charge.getProviderRef(), FEE, "CRC"));

        assertEquals(ChargeStatus.FAILED, charge.getStatus());
        verify(service).onUnpaid(REFERENCE, charge.getId());
    }

    @Test
    void aRejectedRefundStaysPendingUntilTheRetrySucceeds() {
        charge.expire(Instant.now());
        when(gateway.refund(any())).thenReturn(new PaymentGateway.RefundResult(false, "later"));

        chargeService.process("sandbox", paid("e1", FEE, "CRC"));
        assertEquals(ChargeStatus.REFUND_PENDING, charge.getStatus());

        when(gateway.refund(any())).thenReturn(new PaymentGateway.RefundResult(true, "ok"));
        assertFalse(refunds.send(charge.getId(), Instant.now()), "not before its wait ends");
        assertTrue(refunds.send(charge.getId(), Instant.now().plusSeconds(600)));
        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
    }

    @Test
    void aSecondPaymentWithAnotherAmountOnAPaidChargeGoesToReconciliation() {
        chargeService.process("sandbox", paid("e1", FEE, "CRC"));

        Optional<ProviderEventOutcome> outcome = chargeService.process("sandbox", paid("e2", new BigDecimal("99.00"), "CRC"));

        assertEquals(Optional.of(ProviderEventOutcome.RECONCILIATION_REQUIRED), outcome);
        assertEquals(ChargeStatus.PAID, charge.getStatus());
        verify(gateway, never()).refund(any());
    }

    @Test
    void anEventFromAnotherProviderIsIgnored() {
        Optional<ProviderEventOutcome> outcome = chargeService.process("other", paid("e1", FEE, "CRC"));

        assertEquals(Optional.of(ProviderEventOutcome.IGNORED), outcome);
        assertEquals(ChargeStatus.PENDING, charge.getStatus());
    }

    @Test
    void anUnpaidCheckoutExpiresAndReleasesTheRequest() {
        assertFalse(chargeService.expire(charge.getId(), Instant.now()));

        assertTrue(chargeService.expire(charge.getId(), Instant.now().plusSeconds(3600)));
        assertEquals(ChargeStatus.EXPIRED, charge.getStatus());
        verify(service).onUnpaid(REFERENCE, charge.getId());
    }

    @Test
    void onlyAPaidChargeCanBeRefundedByTheAdmin() {
        assertThrows(InvalidStateException.class, () -> chargeService.refund(charge.getId(), "error"));

        chargeService.process("sandbox", paid("e1", FEE, "CRC"));
        chargeService.refund(charge.getId(), "Servicio no prestado");

        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
        assertEquals("Servicio no prestado", charge.getRefundReason());
    }

    @Test
    void aPaidChargeCanBeRefundedInPartsButNeverBeyondItsAmount() {
        chargeService.process("sandbox", paid("e1", FEE, "CRC"));

        chargeService.refundPaid(charge.getId(), new BigDecimal("10000.00"), "Traspaso cancelado");
        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
        assertEquals(0, new BigDecimal("5000.00").compareTo(charge.refundable()));
        verify(gateway).refund(org.mockito.ArgumentMatchers.argThat(request ->
                request.amount().compareTo(new BigDecimal("10000.00")) == 0 && !request.whole()));

        assertThrows(InvalidStateException.class,
                () -> chargeService.refundPaid(charge.getId(), new BigDecimal("5000.01"), "Más de lo pagado"));
        chargeService.refundPaid(charge.getId(), new BigDecimal("5000.00"), "Honorarios retenidos devueltos");
        assertEquals(0, charge.refundable().signum());
        assertThrows(InvalidStateException.class,
                () -> chargeService.refundPaid(charge.getId(), new BigDecimal("1.00"), "Nada más"));
    }

    /** Audit #2: without the provider's answer an overdue charge waits; it is released only after the grace. */
    @Test
    void anOverdueChargeThatCouldNotBeVerifiedExpiresOnlyAfterTheGrace() {
        java.time.Duration grace = java.time.Duration.ofHours(2);
        Instant overdueByOneHour = charge.getExpiresAt().plusSeconds(3600);
        assertFalse(chargeService.expireUnverified(charge.getId(), overdueByOneHour, grace));
        assertEquals(ChargeStatus.PENDING, charge.getStatus());
        verify(service, never()).onUnpaid(any(), any());

        assertTrue(chargeService.expireUnverified(charge.getId(), charge.getExpiresAt().plusSeconds(3 * 3600), grace));
        assertEquals(ChargeStatus.EXPIRED, charge.getStatus());
        verify(service).onUnpaid(REFERENCE, charge.getId());
    }

    @Test
    void closingAPendingChargeExpiresItWithoutCallingTheServiceBack() {
        chargeService.closePending(charge.getId());

        assertEquals(ChargeStatus.EXPIRED, charge.getStatus());
        verify(service, never()).onUnpaid(any(), any());

        chargeService.process("sandbox", paid("late", FEE, "CRC"));
        assertEquals(ChargeStatus.REFUNDED, charge.getStatus(), "a payment after the close is refunded");
        verify(service, never()).onPaid(any(), any());
    }

    @Test
    void theAcceptedReceiptIsKeptOnceTheChargeIsPaid() {
        chargeService.process("sandbox", paid("e1", FEE, "CRC"));
        chargeService.process("sandbox", new GatewayEvent("e2", EventType.NOTICE, charge.getId(), null, null, null, "506"));

        assertEquals(ChargeStatus.PAID, charge.getStatus());
        assertEquals("506", charge.getInvoiceKey());
    }

    @Test
    void theReceiptIsKeptEvenIfItsMessageArrivesBeforeThePayment() {
        chargeService.process("sandbox", new GatewayEvent("e2", EventType.NOTICE, charge.getId(), null, null, null, "506"));
        assertEquals(ChargeStatus.PENDING, charge.getStatus());
        chargeService.process("sandbox", paid("e1", FEE, "CRC"));

        assertEquals(ChargeStatus.PAID, charge.getStatus());
        assertEquals("506", charge.getInvoiceKey());
    }

    @Test
    void aVerifiedMessageWithoutAChargeIsOnlyRecorded() {
        assertEquals(Optional.of(ProviderEventOutcome.IGNORED), chargeService.process("sandbox",
                new GatewayEvent("ping", EventType.NOTICE, null, null, null, null)));
        assertEquals(ChargeStatus.PENDING, charge.getStatus());
    }
}
