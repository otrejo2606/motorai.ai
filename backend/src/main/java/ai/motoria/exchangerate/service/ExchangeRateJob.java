package ai.motoria.exchangerate.service;

import ai.motoria.exchangerate.domain.LoadTrigger;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;

/**
 * Daily load of the BCCR exchange rate (add-tipo-cambio-bccr, design D4), in Costa Rica time:
 * <ul>
 *     <li>{@code motoria.fx.job.cron} (06:20 and 18:20 by default): today's rate and tomorrow's when the BCCR has
 *     already published it (it does in the afternoon);</li>
 *     <li>the catch-up shortly after start and then every {@code motoria.fx.job.catch-up-every}: only when a day of
 *     the last 90 up to today is missing, in a single range query.</li>
 * </ul>
 * Never fails the start: without credentials it only logs; a failed call is recorded and the next run tries again.
 */
@ApplicationScoped
public class ExchangeRateJob {

    @Inject
    ExchangeRateLoader loader;

    @Inject
    ExchangeRateSettings settings;

    @ConfigProperty(name = "motoria.fx.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(cron = "{motoria.fx.job.cron:0 20 6,18 * * ?}", timeZone = "America/Costa_Rica",
            identity = "fx-daily-load", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void daily() {
        run(LoadTrigger.SCHEDULE);
    }

    @Scheduled(every = "{motoria.fx.job.catch-up-every:6h}", delayed = "{motoria.fx.job.startup-delay:30s}",
            identity = "fx-catch-up", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void catchUp() {
        run(LoadTrigger.CATCH_UP);
    }

    void run(LoadTrigger trigger) {
        if (!enabled) {
            return;
        }
        try {
            loader.load(trigger, settings.today(), Instant.now());
        } catch (RuntimeException exception) {
            // The database is down or similar: the next run tries again.
            Log.warnv("fx.job.error trigger={0} error={1}", trigger, exception.getClass().getSimpleName());
        }
    }
}
