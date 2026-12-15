package ai.motoria.listing.service;

import ai.motoria.listing.repository.SavedSearchRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Runs the active search alerts (add-captacion-mercado D4), the ones checked longest ago first. */
@ApplicationScoped
public class SavedSearchAlertJob {

    static final int BATCH = 500;

    @Inject
    SavedSearchRepository savedSearchRepository;

    @Inject
    SavedSearchService savedSearchService;

    @ConfigProperty(name = "motoria.listing.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(every = "{motoria.listing.saved-search.every:15m}", delayed = "1m",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduled() {
        if (enabled) {
            run(Instant.now());
        }
    }

    public int run(Instant now) {
        List<UUID> ids = QuarkusTransaction.requiringNew().call(() -> savedSearchRepository.dueIds(BATCH));
        int notified = 0;
        for (UUID id : ids) {
            try {
                notified += savedSearchService.check(id, now) > 0 ? 1 : 0;
            } catch (RuntimeException exception) {
                Log.warnv(exception, "listing.saved-search.check-failed search={0}", id);
            }
        }
        return notified;
    }
}
