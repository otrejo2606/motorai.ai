package ai.motoria.listing.service;

import ai.motoria.common.port.CurrencyConversionPort;
import ai.motoria.common.signal.ExchangeRateChangedSignal;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;

/**
 * Price of the listings in colones and in dollars (audit finding 5, V122), so the search orders and filters by value
 * whatever the currency of each listing:
 * <ul>
 *     <li>{@link #normalize(Listing)}: one listing, when it is created or its price changes;</li>
 *     <li>{@link #refresh()}: every listing still on sale, in one statement, when the daily rate changes
 *     ({@link ExchangeRateChangedSignal}) and every {@code motoria.listing.price-normalization.every} as the catch-up
 *     (other instances, rows loaded by SQL, a signal lost in a restart). It only writes the rows that differ.</li>
 * </ul>
 * The rate is the reference rate in force ({@link CurrencyConversionPort}): the daily BCCR rate, or the configured one
 * while none is loaded.
 */
@ApplicationScoped
public class ListingPriceNormalizer {

    @Inject
    ListingRepository listingRepository;

    @Inject
    CurrencyConversionPort currencyConversionPort;

    @ConfigProperty(name = "motoria.listing.jobs.enabled", defaultValue = "true")
    boolean enabled = true;

    public void normalize(Listing listing) {
        listing.normalizePrice(currencyConversionPort.colonesPerDollar());
    }

    /** @return rows written */
    @Transactional
    public int refresh() {
        return write();
    }

    private int write() {
        BigDecimal rate = currencyConversionPort.colonesPerDollar();
        if (rate == null || rate.signum() <= 0) {
            return 0;
        }
        int written = listingRepository.normalizePrices(rate);
        if (written > 0) {
            Log.infov("listing.price.normalized rows={0} rate={1}", written, rate);
        }
        return written;
    }

    @Scheduled(every = "{motoria.listing.price-normalization.every:1h}",
            delayed = "{motoria.listing.price-normalization.delay:45s}", identity = "listing-price-normalization",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduled() {
        run("schedule");
    }

    void onRateChanged(@Observes ExchangeRateChangedSignal signal) {
        run("rate-changed");
    }

    /** Never fails the caller: the next run tries again. */
    void run(String trigger) {
        if (!enabled) {
            return;
        }
        try {
            // Its own transaction: a call to refresh() on this would skip the interceptor.
            QuarkusTransaction.requiringNew().call(this::write);
        } catch (RuntimeException exception) {
            Log.warnv("listing.price.normalization.error trigger={0} error={1}", trigger,
                    exception.getClass().getSimpleName());
        }
    }
}
