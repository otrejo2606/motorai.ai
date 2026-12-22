package ai.motoria.exchangerate.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Views of the daily exchange rate (add-tipo-cambio-bccr). Amounts are colones per dollar. */
public final class ExchangeRateViews {

    private ExchangeRateViews() {
    }

    /**
     * Public view: the rate in force today and its variations. {@code available} false (and the rest null or empty)
     * when no daily rate is loaded; the portal then shows no conversion.
     *
     * @param date       date of the published rate in force (may be before today: weekends and gaps)
     * @param rate       reference rate used to convert ({@code side} of the BCCR rates)
     * @param source     BCCR, MANUAL or DEMO (DEMO: example data, never shown as a BCCR rate)
     * @param stale      the rate in force is older than a few days (the loads are failing)
     * @param variations against 1, 7 and 30 days before
     * @param series     last 30 days, oldest first, for a chart
     */
    public record CurrentRate(boolean available, LocalDate today, LocalDate date, BigDecimal rate, String side,
                              BigDecimal buy, BigDecimal sell, String source, boolean stale,
                              List<Variation> variations, List<SeriesPoint> series) {
    }

    public record Variation(int days, BigDecimal past, BigDecimal change, BigDecimal percent) {
    }

    public record SeriesPoint(LocalDate date, BigDecimal rate) {
    }

    public record DayRow(LocalDate date, BigDecimal buy, BigDecimal sell, String source, String note,
                         Instant loadedAt, String loadedBy) {
    }

    public record LoadRunView(UUID id, Instant startedAt, Instant finishedAt, String trigger, String outcome,
                              LocalDate dateFrom, LocalDate dateTo, int daysLoaded, String detail) {
    }

    /**
     * Backoffice view.
     *
     * @param configured the provider has credentials and is enabled (without them the job does not call)
     * @param provider   name of the provider (BCCR)
     * @param lastRun    the most recent load attempt, null when none
     */
    public record AdminStatus(boolean configured, String provider, boolean dailyRateEnabled, CurrentRate current,
                              LoadRunView lastRun, List<LoadRunView> runs, List<DayRow> history) {
    }
}
