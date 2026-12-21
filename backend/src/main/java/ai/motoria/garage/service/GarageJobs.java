package ai.motoria.garage.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Daily job of «Mi Garaje» (add-mi-garaje): the insurance reminders. Each car runs in its own transaction. */
@ApplicationScoped
public class GarageJobs {

    @Inject
    GarageReminderService reminderService;

    @Inject
    GarageSettings settings;

    @ConfigProperty(name = "motoria.garage.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(cron = "{motoria.garage.reminders.cron:0 30 8 * * ?}", timeZone = "America/Costa_Rica",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void reminders() {
        if (enabled) {
            run(LocalDate.now(settings.zone()), Instant.now());
        }
    }

    /** @return reminders sent */
    int run(LocalDate today, Instant now) {
        int sent = 0;
        for (UUID carId : reminderService.due(today)) {
            try {
                if (reminderService.remind(carId, today, now)) {
                    sent++;
                }
            } catch (RuntimeException exception) {
                // Another run sent it first (unique per car and date) or the car changed: the next run decides again.
                Log.warnv("garage.reminder.skipped error={0}", exception.getClass().getSimpleName());
            }
        }
        if (sent > 0) {
            Log.infov("garage.job.reminders sent={0}", sent);
        }
        return sent;
    }
}
