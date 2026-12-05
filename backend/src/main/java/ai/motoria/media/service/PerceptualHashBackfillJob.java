package ai.motoria.media.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.Optional;

/**
 * Computes the perceptual hash of vehicle photos confirmed before F2 (F2 design D12), one batch per run. The cursor
 * lives in memory: after a restart it starts again from the oldest photo still without hash, which is idempotent.
 */
@ApplicationScoped
public class PerceptualHashBackfillJob {

    @Inject
    PerceptualHashService perceptualHashService;

    @ConfigProperty(name = "motoria.media.phash.backfill.enabled", defaultValue = "false")
    boolean enabled;

    @ConfigProperty(name = "motoria.media.phash.backfill.batch-size", defaultValue = "50")
    int batchSize;

    private Instant cursor = Instant.EPOCH;

    @Scheduled(every = "{motoria.media.phash.backfill.every:10m}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        if (!enabled) {
            return;
        }
        Optional<Instant> last = perceptualHashService.backfill(cursor, batchSize);
        if (last.isPresent()) {
            cursor = last.get();
        } else if (!Instant.EPOCH.equals(cursor)) {
            Log.info("Perceptual hash backfill reached the end; restarting from the oldest photo on the next run");
            cursor = Instant.EPOCH;
        }
    }
}
