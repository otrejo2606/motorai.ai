package ai.motoria.listing.service;

import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.UUID;

/**
 * Refreshes the seal evidence of the published listings that have or had a certificate or a seal
 * (add-sello-trust-verified, design D3). Whether the badge is shown always depends on the dates, so this job only
 * picks up new reviews and alerts and notifies the sellers whose seal stopped being active. One listing per
 * transaction; a failure skips that listing until the next run.
 */
@ApplicationScoped
public class TrustSealJob {

    @Inject
    ListingRepository listingRepository;

    @Inject
    TrustSealService trustSealService;

    @Inject
    TrustSealSettings settings;

    @ConfigProperty(name = "motoria.trust-seal.job.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(every = "{motoria.trust-seal.job.every:1h}", delayed = "3m",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduled() {
        if (enabled) {
            run();
        }
    }

    public int run() {
        int refreshed = 0;
        UUID after = null;
        while (true) {
            UUID cursor = after;
            List<UUID> ids = QuarkusTransaction.requiringNew()
                    .call(() -> listingRepository.trustSealCandidates(cursor, settings.batch()));
            if (ids.isEmpty()) {
                break;
            }
            for (UUID id : ids) {
                try {
                    trustSealService.refresh(id);
                    refreshed++;
                } catch (RuntimeException exception) {
                    Log.warnv("listing.trust_seal.refresh_failed listing={0} error={1}", id,
                            exception.getClass().getSimpleName());
                }
            }
            after = ids.get(ids.size() - 1);
            if (ids.size() < settings.batch()) {
                break;
            }
        }
        if (refreshed > 0) {
            Log.infov("listing.trust_seal.refreshed count={0}", refreshed);
        }
        return refreshed;
    }
}
