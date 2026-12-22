package ai.motoria.parts.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;

/**
 * add-marketplace-accesorios: every few minutes, cancels and refunds the orders whose store did not confirm stock in
 * time and completes the delivered orders whose return window closed; on the 1st and 16th (configurable) settles the
 * period that just closed.
 */
@ApplicationScoped
public class PartsJobs {

    @Inject
    PartsSettlementService settlementService;

    @Inject
    OrderService orderService;

    @ConfigProperty(name = "motoria.parts.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(cron = "{motoria.parts.jobs.cron}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void orders() {
        if (!enabled) {
            return;
        }
        int timedOut = orderService.timeOutUnconfirmed();
        int completed = orderService.completeDelivered();
        if (timedOut + completed > 0) {
            Log.infov("parts.job.orders timed_out={0} completed={1}", timedOut, completed);
        }
    }

    @Scheduled(cron = "{motoria.parts.settlement.cron}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void settlements() {
        if (!enabled) {
            return;
        }
        String period = settlementService.lastClosedPeriod();
        int issued = settlementService.generate(period, Instant.now()).size();
        Log.infov("parts.job.settlements period={0} issued={1}", period, issued);
    }
}
