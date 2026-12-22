package ai.motoria.vehicle.dto;

import ai.motoria.common.port.MarketPriceSource;
import ai.motoria.vehicle.domain.FiscalStatistics;

import java.math.BigDecimal;
import java.util.List;

/**
 * Answer of the fiscal value statistics (add-valor-fiscal-estadisticas, D4). Aggregates only: never a vehicle, a plate
 * or a fiscal value of its own. A group below the minimum shows its counts and no figure.
 */
public final class FiscalStatsViews {

    private FiscalStatsViews() {
    }

    /** How the vehicles are grouped. YEAR_RANGE: blocks of five model years (2010–2014). */
    public enum GroupBy {
        BRAND, BRAND_MODEL, BRAND_MODEL_YEAR, YEAR, YEAR_RANGE, BODY_TYPE
    }

    /**
     * @param vehiclesWithFiscalValue vehicles of the country with a fiscal value (after the filters)
     * @param pairs                   of them, those with a market value of the chosen source (outliers included)
     * @param excluded                outliers left out of every figure
     * @param overall                 figures of all the pairs together
     * @param histogram               distribution of the deviation; empty below the minimum
     */
    public record Report(String countryCode, MarketPriceSource source, GroupBy groupBy, int minSamples,
                         BigDecimal colonesPerDollar, double minRatio, double maxRatio, int vehiclesWithFiscalValue,
                         int pairs, int excluded, FiscalStatistics.Summary overall, List<Group> groups,
                         List<FiscalStatistics.BucketCount> histogram) {
    }

    /**
     * One row of the table. Only the fields of the grouping are filled (brand and model in upper case, as normalized
     * for the grouping).
     */
    public record Group(String brand, String model, Integer modelYear, Integer yearFrom, Integer yearTo,
                        String bodyType, FiscalStatistics.Summary stats) {
    }
}
