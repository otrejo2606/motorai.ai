package ai.motoria.ai.service;

import ai.motoria.common.port.ListingFairPricePort;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Refresh of the fair price verdict shown on the card of the search (add-disponibilidad-publica-precio-tarjeta): the
 * PUBLISHED listings whose verdict is missing (new, or cleared by a change of the price) or older than
 * {@code motoria.pricing.verdict.max-age} are computed again, page by page by id through {@link ListingFairPricePort},
 * one short transaction per listing ({@link FairPriceService#refresh(UUID)}). {@code batch-size} is the size of a page
 * and {@code max-per-run} the most listings computed in one run: after deploying V125 the whole catalog is completed
 * over several runs. A listing that fails is logged and skipped; it stays due and is tried again on the next run.
 */
@ApplicationScoped
public class FairPriceVerdictJob {

    @Inject
    ListingFairPricePort listingFairPricePort;

    @Inject
    FairPriceService fairPriceService;

    @ConfigProperty(name = "motoria.pricing.verdict.enabled", defaultValue = "true")
    boolean enabled;

    @ConfigProperty(name = "motoria.pricing.verdict.batch-size", defaultValue = "200")
    int batchSize;

    /** Most listings computed in one run (every page counts), so a run never floods ai_inference. */
    @ConfigProperty(name = "motoria.pricing.verdict.max-per-run", defaultValue = "500")
    int maxPerRun;

    @ConfigProperty(name = "motoria.pricing.verdict.max-age", defaultValue = "PT24H")
    Duration maxAge;

    @Scheduled(every = "{motoria.pricing.verdict.every:1h}",
            delayed = "{motoria.pricing.verdict.delay:5m}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void refreshVerdicts() {
        if (!enabled) {
            return;
        }
        RunResult result = run(Instant.now());
        if (result.refreshed() > 0 || result.failed() > 0) {
            Log.infov("Fair price verdicts refreshed | refreshed={0} failed={1}", result.refreshed(), result.failed());
        }
    }

    /**
     * @param now moment of the run: the listings checked before {@code now - max-age} are due
     */
    RunResult run(Instant now) {
        Instant checkedBefore = now.minus(maxAge == null ? Duration.ofHours(24) : maxAge);
        int size = Math.max(batchSize, 1);
        int limit = Math.max(maxPerRun, 1);
        int refreshed = 0;
        int failed = 0;
        int attempted = 0;
        UUID afterId = null;
        while (attempted < limit) {
            List<UUID> page = listingFairPricePort.listingsToRefresh(checkedBefore, afterId,
                    Math.min(size, limit - attempted));
            if (page.isEmpty()) {
                break;
            }
            for (UUID listingId : page) {
                if (attempted >= limit) {
                    break;
                }
                attempted++;
                try {
                    if (fairPriceService.refresh(listingId)) {
                        refreshed++;
                    }
                } catch (RuntimeException exception) {
                    failed++;
                    Log.warnv("Fair price verdict of a listing skipped | listing={0} error={1}", listingId,
                            exception.getClass().getSimpleName());
                }
            }
            afterId = page.get(page.size() - 1);
        }
        return new RunResult(refreshed, failed);
    }

    record RunResult(int refreshed, int failed) {
    }
}
