package ai.motoria.payment.service;

import ai.motoria.payment.integration.PaymentGateway;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Sends the refunds to the providers. The provider is called outside any database transaction and without holding
 * the lock of the charge:
 * <ol>
 *   <li>a short transaction claims the attempt: counts it and sets when the next one may run (exponential backoff), so
 *       a crash or a second instance cannot send the same refund again at once;</li>
 *   <li>the provider is called (it must be idempotent by {@link PaymentGateway.RefundRequest#key()});</li>
 *   <li>a second short transaction records the accepted refund.</li>
 * </ol>
 * The first attempt runs right after the transaction that decided the refund commits; the maintenance job repeats it
 * while the provider does not accept, up to a number of attempts. After the last one the charge stays REFUND_PENDING
 * and an error is logged: it needs a person (an ADMIN can ask for the refund again from the charges list), and the
 * configured staff get a notice in their inbox ({@link RefundAlerts}).
 */
@ApplicationScoped
public class RefundDispatcher {

    /** Refunds of one charge sent in a row (the one in course and the ones queued behind it). */
    static final int MAX_CHAIN = 5;

    @Inject
    ChargeService chargeService;

    @Inject
    PaymentGateways gateways;

    @Inject
    RefundAlerts alerts;

    public RefundDispatcher() {
    }

    /** For tests: explicit collaborators. */
    public RefundDispatcher(ChargeService chargeService, PaymentGateways gateways) {
        this.chargeService = chargeService;
        this.gateways = gateways;
    }

    /** For tests: explicit collaborators. */
    public RefundDispatcher(ChargeService chargeService, PaymentGateways gateways, RefundAlerts alerts) {
        this(chargeService, gateways);
        this.alerts = alerts;
    }

    /** The first attempt, once the decision to refund is committed. A failure here is retried by the job. */
    void onRefundDue(@Observes(during = TransactionPhase.AFTER_SUCCESS) RefundDue due) {
        try {
            send(due.chargeId(), Instant.now());
        } catch (RuntimeException exception) {
            Log.warnv("payment.refund.dispatch_error charge={0} error={1}", due.chargeId(),
                    exception.getClass().getSimpleName());
        }
    }

    /**
     * Sends the refund in course of a charge if it is due, and then the refunds that were queued behind it.
     *
     * @return true when at least one refund was accepted now
     */
    public boolean send(UUID chargeId, Instant now) {
        boolean accepted = false;
        for (int round = 0; round < MAX_CHAIN && sendOne(chargeId, now); round++) {
            accepted = true;
        }
        return accepted;
    }

    private boolean sendOne(UUID chargeId, Instant now) {
        Optional<ChargeService.RefundAttempt> claimed = chargeService.claimRefund(chargeId, now);
        if (claimed.isEmpty()) {
            return false;
        }
        ChargeService.RefundAttempt attempt = claimed.get();
        Optional<PaymentGateway> gateway = gateways.find(attempt.provider());
        boolean accepted = false;
        boolean waiting = false;
        if (gateway.isEmpty() || attempt.request().providerRef() == null) {
            Log.errorv("payment.refund.blocked charge={0} provider={1}", chargeId, attempt.provider());
        } else if (gateway.get().refundsInTransaction()) {
            PaymentGateway.RefundResult result = chargeService.refundInTransaction(attempt, gateway.get(), now);
            accepted = result != null && result.accepted();
            waiting = result != null && result.waiting();
        } else {
            try {
                PaymentGateway.RefundResult result = gateway.get().refund(attempt.request());
                accepted = result != null && result.accepted();
                waiting = result != null && result.waiting();
                if (!accepted) {
                    Log.warnv("payment.refund.rejected charge={0} attempt={1} detail={2}", chargeId, attempt.number(),
                            result == null ? "-" : result.detail());
                }
            } catch (RuntimeException exception) {
                // Never the message: it could carry provider data.
                Log.warnv("payment.refund.error charge={0} attempt={1} error={2}", chargeId, attempt.number(),
                        exception.getClass().getSimpleName());
            }
            if (accepted) {
                // If this fails the next attempt finds the refund already made at the provider and records it then.
                accepted = chargeService.completeRefund(chargeId, attempt.request().sequence(), now);
            } else if (waiting) {
                chargeService.keepRefundWaiting(chargeId, attempt.request().sequence());
            }
        }
        if (!accepted && !waiting && attempt.last()) {
            Log.errorv("payment.refund.exhausted charge={0} attempts={1} amount={2} {3}: the provider did not accept"
                            + " the refund; it is no longer retried automatically and needs manual action", chargeId,
                    attempt.number(), attempt.request().amount(), attempt.request().currency());
            alertExhausted(chargeId, attempt);
        }
        return accepted;
    }

    /** The notice is a courtesy on top of the log: its failure never interrupts the refunds. */
    private void alertExhausted(UUID chargeId, ChargeService.RefundAttempt attempt) {
        if (alerts == null) {
            return;
        }
        try {
            alerts.exhausted(chargeId, attempt.number(), attempt.request().amount(), attempt.request().currency());
        } catch (RuntimeException exception) {
            Log.warnv("payment.refund.alert_failed charge={0} error={1}", chargeId,
                    exception.getClass().getSimpleName());
        }
    }
}
