package ai.motoria.payment;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-pagos-cybersource: provider-neutral rules added for form-POST providers. An informative event never changes the
 * charge, and the provider's payment reference replaces the checkout reference so a refund can name the payment.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChargeServiceProviderEventsTest {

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
        charge = Charge.open(ChargePurpose.INSPECTION, REFERENCE, UUID.randomUUID(), FEE, "CRC", "Certificación",
                "cybersource", Instant.now().plusSeconds(1800));
        charge.attachCheckout("crc:" + charge.getId(), "https://motoria.example/payments/" + charge.getId());
        when(chargeRepository.lock(charge.getId())).thenReturn(Optional.of(charge));
        when(gateways.find("cybersource")).thenReturn(Optional.of(gateway));
        when(gateway.name()).thenReturn("cybersource");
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

    @Test
    void aNoticeIsRecordedAndTheChargeStaysPending() {
        Optional<ProviderEventOutcome> outcome = chargeService.process("cybersource", new GatewayEvent(
                "sa:decline:1", EventType.NOTICE, charge.getId(), null, FEE, "CRC"));
        assertEquals(Optional.of(ProviderEventOutcome.IGNORED), outcome);
        assertEquals(ChargeStatus.PENDING, charge.getStatus());
        verify(service, never()).onUnpaid(any(), any());
        verify(eventRepository).persist(any(ai.motoria.payment.domain.ProviderEvent.class));
    }

    @Test
    void thePaymentReferenceReplacesTheCheckoutReference() {
        chargeService.process("cybersource", new GatewayEvent("txn:9", EventType.PAID, charge.getId(),
                "crc:" + charge.getId() + ":9", FEE, "CRC"));
        assertEquals(ChargeStatus.PAID, charge.getStatus());
        assertEquals("crc:" + charge.getId() + ":9", charge.getProviderRef());
    }

    @Test
    void aLatePaymentIsRefundedWithItsOwnReference() {
        charge.expire(Instant.now());
        chargeService.process("cybersource", new GatewayEvent("txn:9", EventType.PAID, charge.getId(),
                "crc:" + charge.getId() + ":9", FEE, "CRC"));
        assertEquals(ChargeStatus.REFUNDED, charge.getStatus());
        verify(gateway).refund(org.mockito.ArgumentMatchers.argThat(request ->
                request.providerRef().equals("crc:" + charge.getId() + ":9") && request.amount().compareTo(FEE) == 0
                        && request.currency().equals("CRC") && request.whole()));
    }

    @Test
    void aSecondPaymentDoesNotOverwriteTheReferenceOfASettledCharge() {
        chargeService.process("cybersource", new GatewayEvent("txn:9", EventType.PAID, charge.getId(),
                "crc:" + charge.getId() + ":9", FEE, "CRC"));
        chargeService.process("cybersource", new GatewayEvent("txn:10", EventType.PAID, charge.getId(),
                "crc:" + charge.getId() + ":10", FEE, "CRC"));
        assertEquals("crc:" + charge.getId() + ":9", charge.getProviderRef());
    }
}
