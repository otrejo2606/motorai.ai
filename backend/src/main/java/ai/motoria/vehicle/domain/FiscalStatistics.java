package ai.motoria.vehicle.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Figures of the market value / fiscal value ratio of a group of vehicles (add-valor-fiscal-estadisticas, D4). Pure:
 * no database. A ratio outside [{@link #MIN_RATIO}, {@link #MAX_RATIO}] is an evident outlier (a typo, a price in the
 * wrong currency, a wreck) and is left out, but counted. A group below the minimum of samples gives only its counts:
 * no figure that could describe one vehicle.
 */
public final class FiscalStatistics {

    public static final double MIN_RATIO = 0.1;
    public static final double MAX_RATIO = 10.0;

    /**
     * Buckets of the deviation ((market − fiscal) / fiscal, in %) for the distribution chart: lower bound included,
     * upper bound excluded; null is open.
     */
    public static final List<Bucket> BUCKETS = List.of(
            new Bucket("LT_M50", null, -50.0),
            new Bucket("M50_M25", -50.0, -25.0),
            new Bucket("M25_M10", -25.0, -10.0),
            new Bucket("M10_0", -10.0, 0.0),
            new Bucket("0_10", 0.0, 10.0),
            new Bucket("10_25", 10.0, 25.0),
            new Bucket("25_50", 25.0, 50.0),
            new Bucket("50_100", 50.0, 100.0),
            new Bucket("GE_100", 100.0, null));

    private FiscalStatistics() {
    }

    public record Bucket(String code, Double fromPct, Double toPct) {

        boolean contains(double deviationPct) {
            return (fromPct == null || deviationPct >= fromPct) && (toPct == null || deviationPct < toPct);
        }
    }

    public record BucketCount(String code, Double fromPct, Double toPct, int count) {
    }

    /**
     * @param samples            ratios kept (outliers left out)
     * @param excluded           outliers left out
     * @param enoughSamples      samples reach the minimum; otherwise every figure is null
     * @param medianDeviationPct (median ratio − 1) × 100: how far above (or below) the fiscal value the market is
     * @param stdDevRatio        sample standard deviation of the ratio (n − 1)
     */
    public record Summary(int samples, int excluded, boolean enoughSamples, Double medianRatio, Double meanRatio,
                          Double medianDeviationPct, Double p25Ratio, Double p75Ratio, Double stdDevRatio) {
    }

    public static boolean isOutlier(double ratio) {
        return Double.isNaN(ratio) || ratio < MIN_RATIO || ratio > MAX_RATIO;
    }

    public static Summary summarize(Collection<Double> ratios, int minSamples) {
        List<Double> kept = new ArrayList<>();
        int excluded = 0;
        for (Double ratio : ratios) {
            if (ratio == null || isOutlier(ratio)) {
                excluded++;
            } else {
                kept.add(ratio);
            }
        }
        int n = kept.size();
        if (n == 0 || n < Math.max(1, minSamples)) {
            return new Summary(n, excluded, false, null, null, null, null, null, null);
        }
        kept.sort(Double::compare);
        double mean = kept.stream().mapToDouble(Double::doubleValue).sum() / n;
        double squares = 0;
        for (double ratio : kept) {
            squares += (ratio - mean) * (ratio - mean);
        }
        double stdDev = n > 1 ? Math.sqrt(squares / (n - 1)) : 0.0;
        double median = percentile(kept, 0.5);
        return new Summary(n, excluded, true, round(median), round(mean), round((median - 1) * 100),
                round(percentile(kept, 0.25)), round(percentile(kept, 0.75)), round(stdDev));
    }

    /**
     * Percentile with linear interpolation between the closest ranks (the usual definition of spreadsheets and of
     * PostgreSQL percentile_cont). {@code sorted} must be sorted and not empty.
     */
    public static double percentile(List<Double> sorted, double fraction) {
        if (sorted.isEmpty()) {
            throw new IllegalArgumentException("No values");
        }
        double position = fraction * (sorted.size() - 1);
        int lower = (int) Math.floor(position);
        int upper = (int) Math.ceil(position);
        double weight = position - lower;
        return sorted.get(lower) + (sorted.get(upper) - sorted.get(lower)) * weight;
    }

    /**
     * Distribution of the deviation of the ratios kept, only when they reach the minimum (otherwise empty).
     */
    public static List<BucketCount> histogram(Collection<Double> ratios, int minSamples) {
        List<Double> kept = ratios.stream().filter(ratio -> ratio != null && !isOutlier(ratio)).toList();
        if (kept.isEmpty() || kept.size() < Math.max(1, minSamples)) {
            return List.of();
        }
        List<BucketCount> counts = new ArrayList<>(BUCKETS.size());
        for (Bucket bucket : BUCKETS) {
            int count = (int) kept.stream().filter(ratio -> bucket.contains((ratio - 1) * 100)).count();
            counts.add(new BucketCount(bucket.code(), bucket.fromPct(), bucket.toPct(), count));
        }
        return counts;
    }

    private static Double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}
