package ai.motoria.financing.service;

import ai.motoria.financing.domain.BankAgreement;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.time.YearMonth;

/**
 * Periodic work of the credit study (add-estudio-crediticio D13): on the first day of each month (configurable) the
 * settlement of the previous month for each bank, sent to OmniaBrain. The cron is Costa Rica time.
 */
@ApplicationScoped
public class FinancingJobs {

    @Inject
    SettlementService settlementService;

    @ConfigProperty(name = "motoria.financing.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(cron = "{motoria.financing.settlement.cron}", timeZone = "America/Costa_Rica",
            identity = "financing-settlements", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void settlements() {
        run();
    }

    /**
     * Recovery of a missed monthly run (the backend was down or restarting at the cron time): shortly after startup
     * and a few times a day the last closed month is generated again. {@link SettlementService#generate} skips the
     * banks that already have the settlement of the period (unique bank and period), so repeating it is harmless.
     */
    @Scheduled(every = "{motoria.financing.settlement.catch-up-every:12h}",
            delayed = "{motoria.financing.settlement.startup-delay:5m}", identity = "financing-settlements-catch-up",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void catchUp() {
        run();
    }

    void run() {
        if (!enabled) {
            return;
        }
        String period = YearMonth.now(BankAgreement.ZONE).minusMonths(1).toString();
        int issued = settlementService.generate(period, Instant.now()).size();
        if (issued > 0) {
            Log.infov("financing.job.settlements period={0} issued={1}", period, issued);
        }
    }
}
