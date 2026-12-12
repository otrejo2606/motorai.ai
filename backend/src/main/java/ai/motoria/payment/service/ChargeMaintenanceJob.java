package ai.motoria.payment.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.UUID;

/**
 * Expires unpaid checkouts (so a request does not hold the listing or the vehicle forever) and retries pending
 * refunds. Each charge in its own transaction: one failure does not block the rest.
 */
@ApplicationScoped
public class ChargeMaintenanceJob {

    static final int BATCH = 100;

    @Inject
    ChargeService chargeService;

    @Inject
    ai.motoria.payment.repository.ChargeRepository chargeRepository;

    @ConfigProperty(name = "motoria.payment.maintenance.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(every = "{motoria.payment.maintenance.every:5m}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        if (!enabled) {
            return;
        }
        Instant now = Instant.now();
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
        if (expired > 0 || refunded > 0) {
            Log.infov("payment.maintenance expired={0} refunded={1}", expired, refunded);
        }
    }
}
