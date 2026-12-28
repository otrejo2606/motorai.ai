package ai.motoria.bluebook.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Answers of the price guide (add-bluebook). Aggregates only: no record here has a listing id, a plate, a seller nor
 * the fiscal value. Prices are colones.
 */
public final class BluebookViews {

    public static final String STATUS_OK = "OK";
    /** Not enough Motoria listings, but there are market reference prices in force. */
    public static final String STATUS_REFERENCE_ONLY = "REFERENCE_ONLY";
    public static final String STATUS_INSUFFICIENT = "INSUFFICIENT_DATA";

    public static final String SOURCE_LISTINGS = "MOTORIA_LISTINGS";
    public static final String SOURCE_REFERENCES = "REFERENCE_PRICES";

    private BluebookViews() {
    }

    /**
     * @param make        make key (TOYOTA)
     * @param model       model key (TOYOTA.HILUX)
     * @param brand       brand as sellers write it; null when Motoria has no listing of it
     * @param year        year asked for; null = every year of the model
     * @param listings    published listings of the group (it is said even below the minimum)
     * @param sampleLevel LOW, MEDIUM or HIGH; null without figures
     * @param source      MOTORIA_LISTINGS, REFERENCE_PRICES or null
     * @param figures     null below the minimum sample
     * @param reference   aggregate of the market reference prices in force; null when there is none or no year
     * @param years       years of the model with listings, newest first
     */
    public record Guide(String status, String make, String model, String brand, String modelName, Integer year,
                        String category, String currency, LocalDate asOf, int listings, int minSample,
                        String sampleLevel, String source, Figures figures, Mileage mileage, Trend trend, Sales sales,
                        ReferenceSummary reference, List<YearCount> years, Points points) {
    }

    /**
     * @param low       10th percentile
     * @param high      90th percentile
     * @param listings  listings behind the figures
     * @param excluded  listings left out because their price was clearly a typing mistake
     * @param converted listings in dollars converted with {@code exchangeRate}
     */
    public record Figures(BigDecimal average, BigDecimal median, BigDecimal low, BigDecimal high, int listings,
                          int excluded, int converted, BigDecimal exchangeRate) {
    }

    /** Typical mileage: median and the range of the middle half of the listings (25th to 75th percentile), km. */
    public record Mileage(Integer median, Integer low, Integer high) {
    }

    /**
     * @param series   median price per snapshot day, oldest first; the last point is today
     * @param change30 variation in percent against 30 days ago; null without a snapshot of then
     * @param since    day of the first snapshot of the group
     * @param demo     some point comes from the fictitious rows of the demo seed
     */
    public record Trend(List<TrendPoint> series, BigDecimal change30, BigDecimal change90, LocalDate since,
                        boolean demo) {
    }

    public record TrendPoint(LocalDate date, BigDecimal median, int listings) {
    }

    /**
     * Listings marked as sold in the last {@code periodDays} days.
     *
     * @param closingPriceMedian median of the last price the sold listings had
     */
    public record Sales(int periodDays, int sold, BigDecimal closingPriceMedian, Integer daysListedMedian,
                        LocalDate asOf) {
    }

    /**
     * Market reference prices in force for the model and year, as ONE aggregate. Public: it never carries the name of
     * the source the prices were imported from (that stays in the backoffice); the portal shows it as «Precio de
     * referencia Motoria», an estimate of Motoria, never as listings of Motoria.
     *
     * @param asOf   most recent date of the reference prices used; null when none declares it
     * @param prices reference prices behind the figures (they are NOT listings published in Motoria)
     */
    public record ReferenceSummary(LocalDate asOf, int prices, BigDecimal average, BigDecimal low, BigDecimal high) {
    }

    public record YearCount(int year, int listings, boolean enough) {
    }

    /** Anonymous point of the scatter charts: rounded price, year and rounded mileage. */
    public record Point(BigDecimal price, Integer modelYear, Integer mileage, boolean converted) {
    }

    /** Same shape as the «Comparación de precios» of the report (add-informe-vehiculo), without a subject. */
    public record Points(String status, String currency, String brand, String model, Integer yearFrom, Integer yearTo,
                         int count, int minSample, int converted, BigDecimal exchangeRate, Point subject,
                         List<Point> points) {
    }

    /** A model with enough sample in the last snapshot, and its years with enough sample. */
    public record ModelEntry(String make, String model, String brand, String modelName, String category,
                             String sampleLevel, List<Integer> years) {
    }

    // ---------- Backoffice ----------

    public record Coverage(LocalDate snapshotDate, RunInfo lastRun, int minSample, int models, int modelsWithSample,
                           int yearGroups, int yearGroupsWithSample, boolean truncated, List<CoverageModel> rows) {
    }

    public record RunInfo(LocalDate snapshotDate, String trigger, int groups, int listings, int sold, int priceChanges,
                          Instant finishedAt) {
    }

    public record CoverageModel(String make, String model, String brand, String modelName, String category,
                                int listings, int priced, boolean enough, int sold, boolean demo,
                                List<CoverageYear> years) {
    }

    public record CoverageYear(int year, int listings, int priced, boolean enough) {
    }

    public record SnapshotOutcome(boolean taken, LocalDate day, int groups, int listings, int sold, int priceChanges) {
    }
}
