package ai.motoria.promotion.service;

import ai.motoria.promotion.repository.ListingPromotionRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Marks ended placements as EXPIRED (add-promocion-redes, design D2). Only bookkeeping: whether a listing is featured
 * depends on its date, so a late run never keeps a listing featured.
 */
@ApplicationScoped
public class PromotionExpiryJob {

    @ConfigProperty(name = "motoria.promotion.jobs.enabled", defaultValue = "true")
    boolean enabled;

    private static final int BATCH = 100;

    @Inject
    ListingPromotionRepository promotionRepository;

    @Scheduled(every = "{motoria.promotion.expiry.every:10m}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        if (!enabled) {
            return;
        }
        Instant now = Instant.now();
        List<UUID> ids = QuarkusTransaction.requiringNew().call(() -> promotionRepository.endedActiveIds(now, BATCH));
        int expired = 0;
        for (UUID id : ids) {
            boolean changed = QuarkusTransaction.requiringNew().call(() -> promotionRepository
                    .findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE)
                    .map(promotion -> promotion.expireIfEnded(now))
                    .orElse(false));
            if (changed) {
                expired++;
            }
        }
        if (expired > 0) {
            Log.infov("promotion.expired count={0}", expired);
        }
    }
}
