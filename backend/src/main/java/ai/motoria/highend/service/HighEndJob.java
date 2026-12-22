package ai.motoria.highend.service;

import ai.motoria.common.signal.ListingPublishedSignal;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Keeps the segments current (add-gama-alta-coleccion): a listing is evaluated when it is published, and every run
 * evaluates the active listings again (a price or a version may have changed) and ends the reservations whose days
 * passed.
 */
@ApplicationScoped
public class HighEndJob {

    @Inject
    SegmentService segmentService;

    @Inject
    ReservationService reservationService;

    @ConfigProperty(name = "motoria.high-end.jobs.enabled", defaultValue = "true")
    boolean enabled;

    /** Without a database (the test profile) the job must not query. */
    @ConfigProperty(name = "quarkus.hibernate-orm.active", defaultValue = "true")
    boolean database;

    void onPublished(@Observes ListingPublishedSignal published) {
        segmentService.evaluate(published.listingId());
    }

    @Scheduled(every = "{motoria.high-end.jobs.every:15m}", delayed = "2m",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduled() {
        if (!enabled || !database) {
            return;
        }
        try {
            int expired = reservationService.expireDue();
            int evaluated = segmentService.evaluateAll();
            Log.debugv("high_end.job evaluated={0} expired={1}", evaluated, expired);
        } catch (RuntimeException exception) {
            Log.warnv("high_end.job_failed error={0}", exception.getClass().getSimpleName());
        }
    }
}
