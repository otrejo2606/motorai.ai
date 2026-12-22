package ai.motoria.coverage.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.time.YearMonth;

/**
 * Periodic work of add-respaldo-aliados: overdue claims (design D4), the included warranties that follow the
 * certification of their listing (D11), the financing mirror of the credit requests (D3) and the draft reconciliation
 * of the previous month (D6), and the expiry of the online insurance quotes (D14).
 */
@ApplicationScoped
public class CoverageJobs {

    @Inject
    ClaimService claimService;

    @Inject
    IncludedWarrantyService includedWarrantyService;

    @Inject
    FinancingMirror financingMirror;

    @Inject
    ReconciliationService reconciliationService;

    @Inject
    InsuranceQuoteService quoteService;

    @ConfigProperty(name = "motoria.coverage.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @ConfigProperty(name = "motoria.coverage.jobs.batch", defaultValue = "200")
    int batch;

    @Scheduled(every = "{motoria.coverage.jobs.claims-every:10m}", delayed = "2m",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void claims() {
        if (enabled) {
            int flagged = claimService.flagOverdue(Instant.now(), batch);
            if (flagged > 0) {
                Log.infov("coverage.job.claims.overdue flagged={0}", flagged);
            }
        }
    }

    @Scheduled(every = "{motoria.coverage.jobs.included-every:1h}", delayed = "4m",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void included() {
        if (enabled) {
            includedWarrantyService.refreshWaiting(Instant.now(), batch);
            financingMirror.syncRecent(Instant.now(), batch);
        }
    }

    /** D14: online quotes whose options lapsed, or that nobody answered in time, expire. */
    @Scheduled(every = "{motoria.coverage.jobs.quotes-every:15m}", delayed = "3m",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void quotes() {
        if (enabled) {
            int expired = quoteService.expireDue(Instant.now(), batch);
            if (expired > 0) {
                Log.infov("coverage.job.quotes.expired expired={0}", expired);
            }
        }
    }

    /** First day of each month: draft reconciliation of the previous month (Costa Rica calendar). */
    @Scheduled(cron = "{motoria.coverage.jobs.reconciliation-cron:0 30 6 1 * ?}", timeZone = "America/Costa_Rica",
            identity = "coverage-reconciliation", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void reconciliation() {
        if (enabled) {
            String period = YearMonth.now(ai.motoria.coverage.domain.Agreement.ZONE).minusMonths(1).toString();
            reconciliationService.generateDrafts(period, null);
        }
    }

    /**
     * Recovery of a missed monthly run (the backend was down at the cron time): shortly after startup and a few times a
     * day, the partners with events of the previous month and no reconciliation yet get their draft. Existing
     * reconciliations are not touched.
     */
    @Scheduled(every = "{motoria.coverage.jobs.reconciliation-catch-up-every:12h}",
            delayed = "{motoria.coverage.jobs.reconciliation-startup-delay:5m}",
            identity = "coverage-reconciliation-catch-up", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void reconciliationCatchUp() {
        if (enabled) {
            String period = YearMonth.now(ai.motoria.coverage.domain.Agreement.ZONE).minusMonths(1).toString();
            int created = reconciliationService.generateMissingDrafts(period);
            if (created > 0) {
                Log.infov("coverage.job.reconciliation.catch_up period={0} created={1}", period, created);
            }
        }
    }
}
