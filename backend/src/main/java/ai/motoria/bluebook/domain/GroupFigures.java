package ai.motoria.bluebook.domain;

import ai.motoria.common.port.ListingBluebookPort.Observation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Figures of a group of observations (add-bluebook), prices in colones.
 *
 * @param activeCount  listings of the group
 * @param pricedCount  listings behind the price figures (convertible price, outliers dropped)
 * @param excluded     prices dropped as outliers
 * @param usdCount     priced listings converted from another currency
 * @param mileageLow   25th percentile of the mileage
 * @param mileageHigh  75th percentile of the mileage
 */
public record GroupFigures(int activeCount, int pricedCount, int excluded, int usdCount, BigDecimal median,
                           BigDecimal average, BigDecimal p10, BigDecimal p90, Integer mileageMedian,
                           Integer mileageLow, Integer mileageHigh) {

    public static final String CRC = "CRC";

    /**
     * @param toColones    amount and currency to colones; null when the currency cannot be converted
     * @param outlierFactor see {@link BluebookMath#withoutOutliers(List, double, int)}
     * @param outlierMin   minimum of prices to look for outliers
     */
    public static GroupFigures of(List<Observation> observations, BiFunction<BigDecimal, String, BigDecimal> toColones,
                                  double outlierFactor, int outlierMin) {
        List<Priced> priced = new ArrayList<>();
        List<Integer> mileages = new ArrayList<>();
        for (Observation observation : observations) {
            BigDecimal colones = colones(observation.price(), observation.currency(), toColones);
            if (colones != null) {
                priced.add(new Priced(colones, !CRC.equals(observation.currency())));
            }
            if (observation.mileage() != null && observation.mileage() > 0) {
                mileages.add(observation.mileage());
            }
        }
        List<BigDecimal> all = BluebookMath.sorted(priced.stream().map(Priced::colones).toList());
        List<BigDecimal> kept = BluebookMath.withoutOutliers(all, outlierFactor, outlierMin);
        int usd = 0;
        if (!kept.isEmpty()) {
            BigDecimal low = kept.get(0);
            BigDecimal high = kept.get(kept.size() - 1);
            usd = (int) priced.stream().filter(Priced::converted)
                    .filter(price -> price.colones().compareTo(low) >= 0 && price.colones().compareTo(high) <= 0)
                    .count();
        }
        List<BigDecimal> km = BluebookMath.sorted(mileages.stream().map(BigDecimal::valueOf).toList());
        return new GroupFigures(observations.size(), kept.size(), all.size() - kept.size(), usd,
                BluebookMath.median(kept), BluebookMath.average(kept), BluebookMath.percentile(kept, 0.10),
                BluebookMath.percentile(kept, 0.90), intOf(BluebookMath.median(km)),
                intOf(BluebookMath.percentile(km, 0.25)), intOf(BluebookMath.percentile(km, 0.75)));
    }

    /** The price in whole colones; null when it is not positive or its currency cannot be converted. */
    public static BigDecimal colones(BigDecimal price, String currency,
                                     BiFunction<BigDecimal, String, BigDecimal> toColones) {
        if (price == null || price.signum() <= 0 || currency == null) {
            return null;
        }
        BigDecimal colones = CRC.equals(currency) ? price : toColones.apply(price, currency);
        return colones == null || colones.signum() <= 0 ? null : colones.setScale(0, RoundingMode.HALF_UP);
    }

    private static Integer intOf(BigDecimal value) {
        return value == null ? null : value.intValue();
    }

    private record Priced(BigDecimal colones, boolean converted) {
    }
}
