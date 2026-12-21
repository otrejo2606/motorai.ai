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
 * settlement of the previous month for each bank, sent to OmniaBrain.
 */
@ApplicationScoped
public class FinancingJobs {

    @Inject
    SettlementService settlementService;

    @ConfigProperty(name = "motoria.financing.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @Scheduled(cron = "{motoria.financing.settlement.cron}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void settlements() {
        if (!enabled) {
            return;
        }
        String period = YearMonth.now(BankAgreement.ZONE).minusMonths(1).toString();
        int issued = settlementService.generate(period, Instant.now()).size();
        Log.infov("financing.job.settlements period={0} issued={1}", period, issued);
    }
}
