package ai.motoria.payment.service;

import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
import ai.motoria.payment.domain.ProviderEventOutcome;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.repository.ChargeRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Reconciliation of charges with the provider (add-pagos-cybersource D6): when a notification was lost, the provider
 * is asked for the result. Also for charges already closed without payment (EXPIRED, FAILED), for a while: a payment
 * that still arrives there is given back. The remote call runs outside any database transaction (no lock is held while the
 * provider answers) and the result goes through {@link ChargeService#process}, with the same event id as the
 * notification, so a payment is applied once whichever arrives first.
 */
@ApplicationScoped
public class ChargeReconciliation {

    @Inject
    ChargeRepository chargeRepository;

    @Inject
    ChargeService chargeService;

    @Inject
    PaymentGateways gateways;

    /** What asking the provider about a charge told. */
    public enum Result {
        /** The provider reported a payment and it was applied now (paid, or refunded if it came late). */
        APPLIED,
        /** The provider answered and there is no payment: the charge may be expired. */
        NOT_PAID,
        /** The provider could not be asked or its answer could not be applied: nothing is known, ask again later. */
        UNKNOWN,
        /** The provider of the charge has no lookup: only its notification tells. */
        NOT_RECONCILABLE,
        /** The charge does not exist or is no longer waiting for a payment. */
        SKIPPED
    }

    /** @return true when the provider reported a payment that was applied now */
    public boolean reconcile(UUID chargeId) {
        return check(chargeId, true) == Result.APPLIED;
    }

    /**
     * Asks the provider about a charge that waits for its payment (PENDING) or was closed without one (EXPIRED,
     * FAILED) and applies the payment it reports.
     *
     * @param askProvider false to skip the remote call (the provider is failing in this run): a charge of a provider
     *                    with lookup then answers UNKNOWN
     */
    public Result check(UUID chargeId, boolean askProvider) {
        Optional<Snapshot> snapshot = snapshot(chargeId);
        if (snapshot.isEmpty()) {
            return Result.SKIPPED;
        }
        Snapshot charge = snapshot.get();
        Optional<PaymentGateway> gateway = gateways.find(charge.provider()).filter(PaymentGateway::reconcilable);
        if (gateway.isEmpty()) {
            return Result.NOT_RECONCILABLE;
        }
        if (!askProvider) {
            return Result.UNKNOWN;
        }
        Optional<PaymentGateway.GatewayEvent> event;
        try {
            event = gateway.get().lookup(new PaymentGateway.LookupRequest(charge.id(), charge.providerRef(),
                    charge.amount(), charge.currency(), charge.openedAt()));
        } catch (RuntimeException exception) {
            // Never the message: it could carry provider data. The next run tries again.
            Log.warnv("payment.reconcile.error charge={0} error={1}", chargeId, exception.getClass().getSimpleName());
            return Result.UNKNOWN;
        }
        if (event.isEmpty() || event.get().type() != PaymentGateway.EventType.PAID
                || !chargeId.equals(event.get().chargeId())) {
            try {
                chargeService.markReconciled(chargeId, Instant.now());
            } catch (RuntimeException exception) {
                Log.warnv("payment.reconcile.mark_error charge={0} error={1}", chargeId,
                        exception.getClass().getSimpleName());
            }
            return Result.NOT_PAID;
        }
        try {
            Optional<ProviderEventOutcome> outcome = chargeService.process(gateway.get().name(), event.get());
            outcome.ifPresent(value -> Log.infov("payment.reconcile.applied charge={0} outcome={1}", chargeId, value));
            // Empty: the notification of the same payment was processed first; the charge is not waiting any more.
            return outcome.isPresent() ? Result.APPLIED : Result.SKIPPED;
        } catch (PersistenceException exception) {
            // The notification of the same payment was being processed at the same moment.
            return Result.UNKNOWN;
        }
    }

    Optional<Snapshot> snapshot(UUID chargeId) {
        return QuarkusTransaction.requiringNew().call(() -> chargeRepository.findByIdOptional(chargeId)
                .filter(charge -> charge.getStatus() == ChargeStatus.PENDING
                        || charge.getStatus() == ChargeStatus.EXPIRED || charge.getStatus() == ChargeStatus.FAILED)
                .map(Snapshot::of));
    }

    record Snapshot(UUID id, String provider, String providerRef, java.math.BigDecimal amount, String currency,
                    java.time.Instant openedAt) {

        static Snapshot of(Charge charge) {
            return new Snapshot(charge.getId(), charge.getProvider(), charge.getProviderRef(), charge.getAmount(),
                    charge.getCurrency(), charge.getCreatedAt());
        }
    }
}
