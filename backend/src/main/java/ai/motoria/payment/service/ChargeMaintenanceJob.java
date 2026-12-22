package ai.motoria.payment.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.UUID;

/**
 * Reconciles pending charges with the providers that can be asked, expires unpaid checkouts (so a request does not
 * hold the listing or the vehicle forever) and retries pending
 * refunds. Each charge in its own transaction: one failure does not block the rest.
 */
@ApplicationScoped
public class ChargeMaintenanceJob {

    static final int BATCH = 100;

    @Inject
    ChargeService chargeService;

    @Inject
    ai.motoria.payment.repository.ChargeRepository chargeRepository;

    @Inject
    ChargeReconciliation reconciliation;

    @Inject
    PaymentGateways gateways;

    @ConfigProperty(name = "motoria.payment.maintenance.enabled", defaultValue = "true")
    boolean enabled;

    /** How long a charge waits for its notification before the provider is asked (add-pagos-cybersource D6). */
    @ConfigProperty(name = "motoria.payment.reconcile-after", defaultValue = "PT10M")
    java.time.Duration reconcileAfter;

    /** Lookups per run, kept small as the provider's search guidance asks (15 identifiers or fewer). */
    static final int RECONCILE_BATCH = 15;

    @Scheduled(every = "{motoria.payment.maintenance.every:5m}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        if (!enabled) {
            return;
        }
        Instant now = Instant.now();
        // First ask the provider about pending charges whose notification did not arrive (also those about to expire),
        // so a payment that did happen is applied instead of expiring the charge and refunding it later.
        int reconciled = 0;
        for (UUID id : chargeRepository.pendingIdsForReconciliation(gateways.reconcilable(), now.minus(reconcileAfter),
                RECONCILE_BATCH)) {
            if (reconciliation.reconcile(id)) {
                reconciled++;
            }
        }
        int expired = 0;
        for (UUID id : chargeRepository.expiredPendingIds(now, BATCH)) {
            if (chargeService.expire(id, now)) {
                expired++;
            }
        }
        int refunded = 0;
        for (UUID id : chargeRepository.refundPendingIds(BATCH)) {
            if (chargeService.retryRefund(id, now)) {
                refunded++;
            }
        }
        if (expired > 0 || refunded > 0 || reconciled > 0) {
            Log.infov("payment.maintenance reconciled={0} expired={1} refunded={2}", reconciled, expired, refunded);
        }
    }
}
