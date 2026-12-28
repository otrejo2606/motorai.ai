package ai.motoria.listing.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.List;

/**
 * Registry check of the paid listings (add-publicacion-pagada): a small batch every minute, one listing at a time, so
 * the registry is never queried in bursts. A failed attempt is retried after {@code retry-after}.
 */
@ApplicationScoped
public class ListingRegistryCheckJob {

    @Inject
    ListingRegistryCheckService checkService;

    @ConfigProperty(name = "motoria.listing.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(every = "{motoria.listing.registry-check.every:1m}", delayed = "1m",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduled() {
        if (enabled) {
            run(Instant.now());
        }
    }

    /** @return listings checked */
    public int run(Instant now) {
        List<ListingRegistryCheckService.Target> targets = checkService.pending(now);
        for (ListingRegistryCheckService.Target target : targets) {
            try {
                checkService.check(target);
            } catch (RuntimeException exception) {
                Log.warnv("listing.registry-check.failed listing={0} error={1}", target.listingId(),
                        exception.getClass().getSimpleName());
            }
        }
        return targets.size();
    }
}
