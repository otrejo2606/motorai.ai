package ai.motoria.payment.service;

import ai.motoria.payment.domain.ProviderEventOutcome;
import ai.motoria.payment.integration.PaymentGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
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

/** add-pagos-cybersource D6: a lost notification is recovered by asking the provider; errors never apply anything. */
class ChargeReconciliationTest {

    private final UUID chargeId = UUID.randomUUID();
    private final PaymentGateway gateway = mock(PaymentGateway.class);
    private final ChargeService chargeService = mock(ChargeService.class);
    private Optional<ChargeReconciliation.Snapshot> snapshot;
    private ChargeReconciliation reconciliation;

    @BeforeEach
    void setUp() {
        snapshot = Optional.of(new ChargeReconciliation.Snapshot(chargeId, "cybersource", "crc:" + chargeId,
                new BigDecimal("15000.00"), "CRC", Instant.now()));
        reconciliation = new ChargeReconciliation() {
            @Override
            Optional<Snapshot> snapshot(UUID id) {
                return snapshot;
            }
        };
        reconciliation.chargeService = chargeService;
        reconciliation.gateways = mock(PaymentGateways.class);
        when(reconciliation.gateways.find("cybersource")).thenReturn(Optional.of(gateway));
        when(gateway.name()).thenReturn("cybersource");
        when(gateway.reconcilable()).thenReturn(true);
    }

    @Test
    void aPaymentFoundAtTheProviderIsProcessedLikeItsNotification() {
        PaymentGateway.GatewayEvent paid = new PaymentGateway.GatewayEvent("txn:9", PaymentGateway.EventType.PAID,
                chargeId, "crc:" + chargeId + ":9", new BigDecimal("15000.00"), "CRC");
        when(gateway.lookup(any())).thenReturn(Optional.of(paid));
        when(chargeService.process("cybersource", paid)).thenReturn(Optional.of(ProviderEventOutcome.PAID));
        assertTrue(reconciliation.reconcile(chargeId));
    }

    @Test
    void nothingFoundOrAnErrorAppliesNothing() {
        when(gateway.lookup(any())).thenReturn(Optional.empty());
        assertFalse(reconciliation.reconcile(chargeId));
        when(gateway.lookup(any())).thenThrow(new IllegalStateException("timeout"));
        assertFalse(reconciliation.reconcile(chargeId));
        verify(chargeService, never()).process(any(), any());
    }

    @Test
    void anEventForAnotherChargeOrAChargeNoLongerPendingIsIgnored() {
        when(gateway.lookup(any())).thenReturn(Optional.of(new PaymentGateway.GatewayEvent("txn:9",
                PaymentGateway.EventType.PAID, UUID.randomUUID(), "x", BigDecimal.ONE, "CRC")));
        assertFalse(reconciliation.reconcile(chargeId));
        snapshot = Optional.empty();
        assertFalse(reconciliation.reconcile(chargeId));
        verify(chargeService, never()).process(any(), any());
    }

    // ---------- audit #2 ----------

    @Test
    void anAnswerWithoutPaymentIsToldApartFromAFailedLookup() {
        when(gateway.lookup(any())).thenReturn(Optional.empty());
        assertEquals(ChargeReconciliation.Result.NOT_PAID, reconciliation.check(chargeId, true));
        verify(chargeService).markReconciled(org.mockito.ArgumentMatchers.eq(chargeId), any());

        when(gateway.lookup(any())).thenThrow(new IllegalStateException("timeout"));
        assertEquals(ChargeReconciliation.Result.UNKNOWN, reconciliation.check(chargeId, true));
        verify(chargeService, org.mockito.Mockito.times(1)).markReconciled(any(), any());
    }

    @Test
    void aProviderWithoutLookupIsNotAsked() {
        when(gateway.reconcilable()).thenReturn(false);
        assertEquals(ChargeReconciliation.Result.NOT_RECONCILABLE, reconciliation.check(chargeId, true));
        verify(gateway, never()).lookup(any());
    }

    @Test
    void theRemoteCallCanBeSkipped() {
        assertEquals(ChargeReconciliation.Result.UNKNOWN, reconciliation.check(chargeId, false));
        verify(gateway, never()).lookup(any());
    }

    @Test
    void aPaymentFoundForAClosedChargeIsAppliedSoItIsRefunded() {
        // The snapshot of a charge that already EXPIRED is offered too (see ChargeReconciliation#snapshot).
        PaymentGateway.GatewayEvent paid = new PaymentGateway.GatewayEvent("txn:9", PaymentGateway.EventType.PAID,
                chargeId, "crc:" + chargeId + ":9", new BigDecimal("15000.00"), "CRC");
        when(gateway.lookup(any())).thenReturn(Optional.of(paid));
        when(chargeService.process("cybersource", paid)).thenReturn(
                Optional.of(ProviderEventOutcome.LATE_PAYMENT_REFUND));

        assertEquals(ChargeReconciliation.Result.APPLIED, reconciliation.check(chargeId, true));
    }
}
