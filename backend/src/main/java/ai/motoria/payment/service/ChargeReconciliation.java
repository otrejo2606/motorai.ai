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

import java.util.Optional;
import java.util.UUID;

/**
 * Reconciliation of pending charges with the provider (add-pagos-cybersource D6): when a notification was lost, the
 * provider is asked for the result. The remote call runs outside any database transaction (no lock is held while the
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

    /** @return true when the provider reported a payment that was applied now */
    public boolean reconcile(UUID chargeId) {
        Optional<Snapshot> snapshot = snapshot(chargeId);
        if (snapshot.isEmpty()) {
            return false;
        }
        Snapshot charge = snapshot.get();
        Optional<PaymentGateway> gateway = gateways.find(charge.provider()).filter(PaymentGateway::reconcilable);
        if (gateway.isEmpty()) {
            return false;
        }
        Optional<PaymentGateway.GatewayEvent> event;
        try {
            event = gateway.get().lookup(new PaymentGateway.LookupRequest(charge.id(), charge.providerRef(),
                    charge.amount(), charge.currency(), charge.openedAt()));
        } catch (RuntimeException exception) {
            // Never the message: it could carry provider data. The next run tries again.
            Log.warnv("payment.reconcile.error charge={0} error={1}", chargeId, exception.getClass().getSimpleName());
            return false;
        }
        if (event.isEmpty() || event.get().type() != PaymentGateway.EventType.PAID
                || !chargeId.equals(event.get().chargeId())) {
            return false;
        }
        try {
            Optional<ProviderEventOutcome> outcome = chargeService.process(gateway.get().name(), event.get());
            outcome.ifPresent(value -> Log.infov("payment.reconcile.applied charge={0} outcome={1}", chargeId, value));
            return outcome.isPresent();
        } catch (PersistenceException exception) {
            // The notification of the same payment was being processed at the same moment.
            return false;
        }
    }

    Optional<Snapshot> snapshot(UUID chargeId) {
        return QuarkusTransaction.requiringNew().call(() -> chargeRepository.findByIdOptional(chargeId)
                .filter(charge -> charge.getStatus() == ChargeStatus.PENDING)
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
