package ai.motoria.bluebook.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Arithmetic of the price guide (add-bluebook). Pure. Percentiles use linear interpolation between the closest ranks
 * (the same rule as PostgreSQL {@code percentile_cont}).
 */
public final class BluebookMath {

    private BluebookMath() {
    }

    public static List<BigDecimal> sorted(List<BigDecimal> values) {
        List<BigDecimal> copy = new ArrayList<>(values);
        copy.sort(Comparator.naturalOrder());
        return copy;
    }

    /**
     * @param sorted     ascending
     * @param percentile 0 to 1
     * @return null for an empty list
     */
    public static BigDecimal percentile(List<BigDecimal> sorted, double percentile) {
        if (sorted.isEmpty()) {
            return null;
        }
        double rank = Math.max(0, Math.min(1, percentile)) * (sorted.size() - 1);
        int below = (int) Math.floor(rank);
        int above = Math.min(sorted.size() - 1, below + 1);
        BigDecimal weight = BigDecimal.valueOf(rank - below);
        BigDecimal low = sorted.get(below);
        return low.add(sorted.get(above).subtract(low).multiply(weight)).setScale(0, RoundingMode.HALF_UP);
    }

    public static BigDecimal median(List<BigDecimal> sorted) {
        return percentile(sorted, 0.5);
    }

    public static BigDecimal average(List<BigDecimal> values) {
        if (values.isEmpty()) {
            return null;
        }
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(values.size()), 0, RoundingMode.HALF_UP);
    }

    public static Integer medianInt(List<Integer> values) {
        if (values.isEmpty()) {
            return null;
        }
        BigDecimal median = median(sorted(values.stream().map(BigDecimal::valueOf).toList()));
        return median.intValue();
    }

    /**
     * Drops the prices that are clearly a typing mistake (a zero more or less): the ones outside
     * {@code [median / factor, median * factor]}. With fewer than {@code minCount} prices, or a factor of 1 or less,
     * nothing is dropped (there is no reliable median to compare with).
     *
     * @param sorted ascending
     */
    public static List<BigDecimal> withoutOutliers(List<BigDecimal> sorted, double factor, int minCount) {
        if (factor <= 1 || sorted.size() < Math.max(3, minCount)) {
            return sorted;
        }
        BigDecimal median = median(sorted);
        BigDecimal low = median.divide(BigDecimal.valueOf(factor), 2, RoundingMode.HALF_UP);
        BigDecimal high = median.multiply(BigDecimal.valueOf(factor));
        return sorted.stream().filter(price -> price.compareTo(low) >= 0 && price.compareTo(high) <= 0).toList();
    }

    /** Rounds to a multiple of {@code step} (public figures are not shown to the colón). */
    public static BigDecimal round(BigDecimal value, int step) {
        if (value == null || step <= 1) {
            return value;
        }
        BigDecimal size = BigDecimal.valueOf(step);
        return value.divide(size, 0, RoundingMode.HALF_UP).multiply(size);
    }

    /**
     * Variation of {@code current} against {@code past} in percent with one decimal; null when it cannot be computed.
     */
    public static BigDecimal changePercent(BigDecimal current, BigDecimal past) {
        if (current == null || past == null || past.signum() <= 0) {
            return null;
        }
        return current.subtract(past).multiply(BigDecimal.valueOf(100)).divide(past, 1, RoundingMode.HALF_UP);
    }
}
