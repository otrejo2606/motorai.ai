package ai.motoria.payment.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.UUID;

/**
 * Reconciles pending charges with the providers that can be asked, expires unpaid checkouts once the provider
 * confirmed there is no payment (so a request does not hold the listing or the vehicle forever), keeps asking about
 * the charges closed in the last hours (late payments are refunded) and retries pending refunds. Each charge in its own transaction: one failure does not block the rest.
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
    RefundDispatcher refunds;

    @Inject
    PaymentGateways gateways;

    @ConfigProperty(name = "motoria.payment.maintenance.enabled", defaultValue = "true")
    boolean enabled;

    /** How long a charge waits for its notification before the provider is asked (add-pagos-cybersource D6). */
    @ConfigProperty(name = "motoria.payment.reconcile-after", defaultValue = "PT10M")
    java.time.Duration reconcileAfter;

    /** Lookups per run, kept small as the provider's search guidance asks (15 identifiers or fewer). */
    static final int RECONCILE_BATCH = 15;

    /** After this many lookups that failed in one run the provider is taken as down and is not asked again in it. */
    static final int MAX_FAILED_LOOKUPS = 3;

    /**
     * How long an overdue charge waits for a provider that cannot be asked before it is expired anyway (the service is
     * released; a payment found later is refunded).
     */
    @ConfigProperty(name = "motoria.payment.expire-unverified-after", defaultValue = "PT2H")
    java.time.Duration expireUnverifiedAfter;

    /** For how long after it closed an EXPIRED or FAILED charge is still asked about, and how often. */
    @ConfigProperty(name = "motoria.payment.reconcile-closed-for", defaultValue = "PT48H")
    java.time.Duration reconcileClosedFor;

    @ConfigProperty(name = "motoria.payment.reconcile-closed-every", defaultValue = "PT1H")
    java.time.Duration reconcileClosedEvery;

    @Scheduled(every = "{motoria.payment.maintenance.every:5m}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        if (!enabled) {
            return;
        }
        Instant now = Instant.now();
        // First ask the provider about pending charges whose notification did not arrive, so a payment that did happen
        // is applied without waiting for the deadline.
        int reconciled = 0;
        for (UUID id : chargeRepository.pendingIdsForReconciliation(gateways.reconcilable(), now.minus(reconcileAfter),
                now, RECONCILE_BATCH)) {
            if (reconciliation.reconcile(id)) {
                reconciled++;
            }
        }
        // A charge past its deadline expires only when its provider answered «no payment» (or has no lookup): expiring
        // without asking would release the service of somebody who paid. If the provider cannot be asked, the charge
        // waits for the next run, up to expireUnverifiedAfter.
        int expired = 0;
        int failedLookups = 0;
        for (UUID id : chargeRepository.expiredPendingIds(now, BATCH)) {
            ChargeReconciliation.Result result = reconciliation.check(id, failedLookups < MAX_FAILED_LOOKUPS);
            switch (result) {
                case APPLIED -> reconciled++;
                case NOT_PAID, NOT_RECONCILABLE -> {
                    if (chargeService.expire(id, now)) {
                        expired++;
                    }
                }
                case UNKNOWN -> {
                    failedLookups++;
                    if (chargeService.expireUnverified(id, now, expireUnverifiedAfter)) {
                        expired++;
                    }
                }
                default -> {
                    // No longer pending.
                }
            }
        }
        // Charges closed without payment are still asked about for a while: a form signed just before the expiry can
        // be paid after it, and that money has to go back (late payment) even if its notification is lost.
        if (failedLookups < MAX_FAILED_LOOKUPS) {
            for (UUID id : chargeRepository.closedIdsForReconciliation(gateways.reconcilable(),
                    now.minus(reconcileClosedFor), now.minus(reconcileClosedEvery), RECONCILE_BATCH)) {
                ChargeReconciliation.Result result = reconciliation.check(id, failedLookups < MAX_FAILED_LOOKUPS);
                if (result == ChargeReconciliation.Result.APPLIED) {
                    reconciled++;
                } else if (result == ChargeReconciliation.Result.UNKNOWN) {
                    failedLookups++;
                }
            }
        }
        int refunded = 0;
        for (UUID id : chargeRepository.refundPendingIds(now, chargeService.refundMaxAttempts(), BATCH)) {
            if (refunds.send(id, now)) {
                refunded++;
            }
        }
        if (expired > 0 || refunded > 0 || reconciled > 0) {
            Log.infov("payment.maintenance reconciled={0} expired={1} refunded={2}", reconciled, expired, refunded);
        }
    }
}
