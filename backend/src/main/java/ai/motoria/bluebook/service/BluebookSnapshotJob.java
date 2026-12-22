package ai.motoria.bluebook.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Daily snapshot of the price guide (add-bluebook), in Costa Rica time:
 * <ul>
 *     <li>{@code motoria.bluebook.job.cron} (06:40 by default, after the daily exchange rate): the snapshot of the day;</li>
 *     <li>the catch-up shortly after start and then every {@code motoria.bluebook.job.catch-up-every}: takes today's
 *     snapshot when it is missing (the service was down at that time, or the run failed).</li>
 * </ul>
 * Both are idempotent: a day that already has its run is skipped. Never fails the start.
 */
@ApplicationScoped
public class BluebookSnapshotJob {

    @Inject
    BluebookSnapshotService snapshots;

    @Inject
    BluebookSettings settings;

    @ConfigProperty(name = "motoria.bluebook.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(cron = "{motoria.bluebook.job.cron:0 40 6 * * ?}", timeZone = "America/Costa_Rica",
            identity = "bluebook-daily-snapshot", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void daily() {
        run(BluebookSnapshotService.TRIGGER_SCHEDULE);
    }

    @Scheduled(every = "{motoria.bluebook.job.catch-up-every:3h}", delayed = "{motoria.bluebook.job.startup-delay:90s}",
            identity = "bluebook-catch-up", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void catchUp() {
        run(BluebookSnapshotService.TRIGGER_CATCH_UP);
    }

    void run(String trigger) {
        if (!enabled) {
            return;
        }
        try {
            snapshots.take(settings.today(), trigger, false);
        } catch (RuntimeException exception) {
            // The database is down or similar: the next run tries again.
            Log.warnv("bluebook.job.error trigger={0} error={1}", trigger, exception.getClass().getSimpleName());
        }
    }
}
