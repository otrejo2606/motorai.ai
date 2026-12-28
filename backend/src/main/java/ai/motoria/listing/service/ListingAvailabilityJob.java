package ai.motoria.listing.service;

import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * "¿Sigue disponible?" (add-captacion-mercado D1): a published listing stays until it is sold; every
 * {@code interval-days} the seller confirms with one click. After {@code max-reminders} unanswered reminders, each
 * {@code reminder-gap-days} apart, the listing is paused (hidden, never deleted).
 */
@ApplicationScoped
public class ListingAvailabilityJob {

    static final int BATCH = 200;

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingAvailabilityService availabilityService;

    @ConfigProperty(name = "motoria.listing.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @ConfigProperty(name = "motoria.listing.availability.interval-days", defaultValue = "30")
    int intervalDays;

    @ConfigProperty(name = "motoria.listing.availability.reminder-gap-days", defaultValue = "7")
    int reminderGapDays;

    @ConfigProperty(name = "motoria.listing.availability.max-reminders", defaultValue = "2")
    int maxReminders;

    @Scheduled(every = "{motoria.listing.availability.every:6h}", delayed = "2m",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduled() {
        if (enabled) {
            run(Instant.now());
        }
    }

    /** @return {reminded, paused} */
    public int[] run(Instant now) {
        Instant gap = now.minus(Duration.ofDays(reminderGapDays));
        List<UUID> toPause = QuarkusTransaction.requiringNew()
                .call(() -> listingRepository.dueForPause(gap, maxReminders, BATCH));
        int paused = 0;
        for (UUID id : toPause) {
            try {
                if (availabilityService.pause(id, now)) {
                    paused++;
                }
            } catch (RuntimeException exception) {
                Log.warnv(exception, "listing.availability.pause-failed listing={0}", id);
            }
        }
        Instant cycle = now.minus(Duration.ofDays(intervalDays));
        List<UUID> toRemind = QuarkusTransaction.requiringNew()
                .call(() -> listingRepository.dueForAvailabilityReminder(cycle, gap, maxReminders, BATCH));
        int reminded = 0;
        for (UUID id : toRemind) {
            try {
                if (availabilityService.remind(id, now)) {
                    reminded++;
                }
            } catch (RuntimeException exception) {
                Log.warnv(exception, "listing.availability.remind-failed listing={0}", id);
            }
        }
        if (reminded + paused > 0) {
            Log.infov("listing.availability.run reminded={0} paused={1}", reminded, paused);
        }
        return new int[]{reminded, paused};
    }
}
