package ai.motoria.payment.service;

import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.MotoriaException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.transaction.SystemException;
import jakarta.transaction.TransactionManager;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Test bean with the same transactional shape as the refunds: a refusal that must not doom the caller's transaction
 * ({@code dontRollbackOn}, like {@code ChargeService#refundPaid}) and work done in a new transaction from an
 * after-commit observer (like {@code RefundDispatcher} calling {@code ChargeService#claimRefund}).
 */
@ApplicationScoped
public class RefundTransactionProbe {

    public record Probe(String name) {
    }

    @Inject
    TransactionManager transactions;

    private final List<String> observed = new CopyOnWriteArrayList<>();

    public List<String> observed() {
        return List.copyOf(observed);
    }

    @Transactional(dontRollbackOn = MotoriaException.class)
    public void refuseLikeRefundPaid() {
        throw new InvalidStateException("PAYMENT_CHARGE_INVALID_STATE", "refused");
    }

    @Transactional
    public void refuseWithTheDefault() {
        throw new InvalidStateException("PAYMENT_CHARGE_INVALID_STATE", "refused");
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public int statusInANewTransaction() throws SystemException {
        return transactions.getStatus();
    }

    void afterCommit(@Observes(during = TransactionPhase.AFTER_SUCCESS) Probe probe) throws SystemException {
        observed.add(probe.name() + ":" + statusInANewTransaction());
    }
}
