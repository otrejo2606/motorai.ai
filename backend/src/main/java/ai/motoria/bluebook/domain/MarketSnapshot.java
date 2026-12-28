package ai.motoria.bluebook.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One row of {@code bluebook.market_snapshot}: the market of a make, model, year and category on a day (add-bluebook).
 * Aggregates only.
 *
 * @param modelYear          0 = every year of the model
 * @param periodDays         days before the snapshot the sold figures cover
 * @param closingPriceMedian median of the last price of the listings sold in the period, colones
 * @param demo               fictitious row of the demo seed
 */
public record MarketSnapshot(String countryCode, LocalDate snapshotDate, String makeKey, String modelKey, String brand,
                             String model, int modelYear, String category, int activeCount, int pricedCount,
                             BigDecimal priceMedian, BigDecimal priceAverage, BigDecimal priceP10, BigDecimal priceP90,
                             Integer mileageMedian, int usdCount, BigDecimal fxRate, int periodDays, int soldCount,
                             BigDecimal closingPriceMedian, Integer daysListedMedian, boolean demo) {

    public static final int ALL_YEARS = 0;
}
