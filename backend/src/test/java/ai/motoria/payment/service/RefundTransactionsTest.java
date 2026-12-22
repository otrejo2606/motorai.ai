package ai.motoria.payment.service;

import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.payment.integration.PaymentGateway;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.TransactionManager;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The transactional behaviour the refunds rely on, with the real transaction manager (audit #4 and #7):
 * a refusal of {@code refundPaid} does not doom the transaction of the module that catches it, and the provider is
 * called only after the decision commits, outside that transaction.
 */
@QuarkusTest
class RefundTransactionsTest {

    @InjectMock
    ChargeService chargeService;

    @InjectMock
    PaymentGateways gateways;

    @Inject
    Event<RefundDue> refundDue;

    @Inject
    Event<RefundTransactionProbe.Probe> probes;

    @Inject
    RefundTransactionProbe probe;

    @Inject
    TransactionManager transactions;

    @Test
    void aRefusalCaughtByTheCallerDoesNotDoomItsTransaction() {
        AtomicInteger withDontRollbackOn = new AtomicInteger(-1);
        AtomicInteger withTheDefault = new AtomicInteger(-1);

        QuarkusTransaction.requiringNew().run(() -> {
            assertThrows(InvalidStateException.class, probe::refuseLikeRefundPaid);
            withDontRollbackOn.set(status());
        });
        assertThrows(RuntimeException.class, () -> QuarkusTransaction.requiringNew().run(() -> {
            assertThrows(InvalidStateException.class, probe::refuseWithTheDefault);
            withTheDefault.set(status());
        }), "the commit fails: the transaction was doomed although the exception was caught");

        assertEquals(Status.STATUS_ACTIVE, withDontRollbackOn.get(), "the caller's changes still commit");
        assertEquals(Status.STATUS_MARKED_ROLLBACK, withTheDefault.get(), "what happened before the fix");
    }

    @Test
    void theRefundIsSentOnlyAfterTheDecisionCommitsAndOutsideItsTransaction() {
        UUID chargeId = UUID.randomUUID();
        PaymentGateway gateway = org.mockito.Mockito.mock(PaymentGateway.class);
        AtomicInteger statusAtTheProvider = new AtomicInteger(-1);
        when(gateways.find("cybersource")).thenReturn(Optional.of(gateway));
        when(chargeService.claimRefund(eq(chargeId), any())).thenReturn(Optional.of(new ChargeService.RefundAttempt(
                "cybersource", new PaymentGateway.RefundRequest(chargeId, "crc:" + chargeId + ":1",
                new BigDecimal("15000.00"), "CRC", new BigDecimal("15000.00"), BigDecimal.ZERO, 1), 1, false)))
                .thenReturn(Optional.empty());
        when(gateway.refund(any())).thenAnswer(call -> {
            statusAtTheProvider.set(status());
            return new PaymentGateway.RefundResult(true, "ok");
        });
        when(chargeService.completeRefund(eq(chargeId), eq(1), any())).thenReturn(true);

        QuarkusTransaction.requiringNew().run(() -> {
            refundDue.fire(new RefundDue(chargeId));
            verify(chargeService, never()).claimRefund(any(), any());
            verify(gateway, never()).refund(any());
        });

        verify(gateway).refund(any());
        verify(chargeService).completeRefund(eq(chargeId), eq(1), any());
        assertTrue(statusAtTheProvider.get() != Status.STATUS_ACTIVE,
                "no transaction is open while the provider is called: " + statusAtTheProvider.get());
    }

    @Test
    void aDecisionThatIsRolledBackSendsNothing() {
        UUID chargeId = UUID.randomUUID();

        assertThrows(RuntimeException.class, () -> QuarkusTransaction.requiringNew().run(() -> {
            refundDue.fire(new RefundDue(chargeId));
            QuarkusTransaction.setRollbackOnly();
        }));

        verify(chargeService, never()).claimRefund(eq(chargeId), any());
    }

    @Test
    void aNewTransactionCanBeOpenedFromTheAfterCommitObserver() {
        String name = "probe-" + UUID.randomUUID();

        QuarkusTransaction.requiringNew().run(() -> probes.fire(new RefundTransactionProbe.Probe(name)));

        // claimRefund and completeRefund are REQUIRES_NEW: each one gets a transaction of its own there.
        assertTrue(probe.observed().contains(name + ":" + Status.STATUS_ACTIVE), probe.observed().toString());
    }

    private int status() {
        try {
            return transactions.getStatus();
        } catch (jakarta.transaction.SystemException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
