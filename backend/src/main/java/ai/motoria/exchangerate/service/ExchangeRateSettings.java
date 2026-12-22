package ai.motoria.exchangerate.service;

import ai.motoria.exchangerate.domain.RateSide;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;

/** Settings of the daily exchange rate (add-tipo-cambio-bccr). */
@ApplicationScoped
public class ExchangeRateSettings {

    /** Conversions use the daily rate; false: every module keeps its configured rate (switch for operations). */
    @ConfigProperty(name = "motoria.fx.daily-rate.enabled", defaultValue = "true")
    boolean dailyRateEnabled = true;

    @ConfigProperty(name = "motoria.fx.reference-side", defaultValue = "SELL")
    RateSide referenceSide = RateSide.SELL;

    @ConfigProperty(name = "motoria.fx.zone", defaultValue = "America/Costa_Rica")
    String zone = "America/Costa_Rica";

    /** Days back the loads keep complete (the catch-up after start fills a gap in one range query). */
    @ConfigProperty(name = "motoria.fx.backfill-days", defaultValue = "90")
    int backfillDays = 90;

    /** How long the rate in force and the public view are kept in memory. */
    @ConfigProperty(name = "motoria.fx.cache-ttl", defaultValue = "PT5M")
    Duration cacheTtl = Duration.ofMinutes(5);

    /** A rate in force older than this many days is shown as stale (the job is not loading). */
    @ConfigProperty(name = "motoria.fx.stale-after-days", defaultValue = "4")
    int staleAfterDays = 4;

    /** Plausible range of a manual rate, colones per dollar (a typo such as 5050 or 50.5 is refused). */
    @ConfigProperty(name = "motoria.fx.manual.min", defaultValue = "100")
    BigDecimal manualMin = new BigDecimal("100");

    @ConfigProperty(name = "motoria.fx.manual.max", defaultValue = "2000")
    BigDecimal manualMax = new BigDecimal("2000");

    public boolean dailyRateEnabled() {
        return dailyRateEnabled;
    }

    public RateSide referenceSide() {
        return referenceSide == null ? RateSide.SELL : referenceSide;
    }

    public ZoneId zone() {
        return ZoneId.of(zone);
    }

    public LocalDate today() {
        return LocalDate.now(zone());
    }

    public int backfillDays() {
        return Math.max(2, Math.min(backfillDays, 365));
    }

    public Duration cacheTtl() {
        return cacheTtl == null || cacheTtl.isNegative() ? Duration.ZERO : cacheTtl;
    }

    public int staleAfterDays() {
        return Math.max(1, staleAfterDays);
    }

    public BigDecimal manualMin() {
        return manualMin;
    }

    public BigDecimal manualMax() {
        return manualMax;
    }
}
