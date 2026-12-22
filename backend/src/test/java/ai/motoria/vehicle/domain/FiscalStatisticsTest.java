package ai.motoria.vehicle.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Figures of the market / fiscal ratio (add-valor-fiscal-estadisticas, D4).
 */
class FiscalStatisticsTest {

    @Test
    void medianPercentilesMeanAndStandardDeviation() {
        FiscalStatistics.Summary summary = FiscalStatistics.summarize(List.of(1.4, 1.0, 1.2, 0.8, 1.6), 5);

        assertTrue(summary.enoughSamples());
        assertEquals(5, summary.samples());
        assertEquals(0, summary.excluded());
        assertEquals(1.2, summary.medianRatio());
        assertEquals(1.2, summary.meanRatio());
        assertEquals(20.0, summary.medianDeviationPct());
        assertEquals(1.0, summary.p25Ratio());
        assertEquals(1.4, summary.p75Ratio());
        // Sample standard deviation: sqrt(0.4 / 4).
        assertEquals(0.3162, summary.stdDevRatio());
    }

    @Test
    void evenCountsInterpolateBetweenTheClosestRanks() {
        FiscalStatistics.Summary summary = FiscalStatistics.summarize(List.of(0.9, 1.1, 1.3, 1.5, 0.7, 2.0), 5);

        // Sorted: 0.7 0.9 1.1 1.3 1.5 2.0
        assertEquals(1.2, summary.medianRatio());
        assertEquals(0.95, summary.p25Ratio());
        assertEquals(1.45, summary.p75Ratio());
        assertEquals(20.0, summary.medianDeviationPct());
    }

    @Test
    void evidentOutliersAreLeftOutAndCounted() {
        FiscalStatistics.Summary summary = FiscalStatistics.summarize(
                List.of(1.0, 1.0, 1.0, 1.0, 1.0, 0.05, 12.0, 0.1, 10.0), 5);

        assertEquals(7, summary.samples());
        assertEquals(2, summary.excluded());
        assertEquals(1.0, summary.medianRatio());
        assertTrue(FiscalStatistics.isOutlier(0.0999));
        assertTrue(FiscalStatistics.isOutlier(10.01));
        assertFalse(FiscalStatistics.isOutlier(0.1));
        assertFalse(FiscalStatistics.isOutlier(10.0));
    }

    @Test
    void belowTheMinimumOnlyTheCountsAreGiven() {
        FiscalStatistics.Summary summary = FiscalStatistics.summarize(List.of(1.1, 1.2, 1.3, 1.4, 50.0), 5);

        assertFalse(summary.enoughSamples());
        assertEquals(4, summary.samples());
        assertEquals(1, summary.excluded());
        assertNull(summary.medianRatio());
        assertNull(summary.meanRatio());
        assertNull(summary.p25Ratio());
        assertNull(summary.stdDevRatio());
        assertTrue(FiscalStatistics.histogram(List.of(1.1, 1.2, 1.3, 1.4), 5).isEmpty());
    }

    @Test
    void histogramCountsTheDeviationOfTheRatiosKept() {
        List<FiscalStatistics.BucketCount> histogram = FiscalStatistics.histogram(
                List.of(0.4, 0.6, 0.95, 1.0, 1.05, 1.2, 2.5, 20.0), 5);

        assertEquals(FiscalStatistics.BUCKETS.size(), histogram.size());
        assertEquals(1, count(histogram, "LT_M50"));
        assertEquals(1, count(histogram, "M50_M25"));
        assertEquals(1, count(histogram, "M10_0"));
        assertEquals(2, count(histogram, "0_10"));
        assertEquals(1, count(histogram, "10_25"));
        assertEquals(1, count(histogram, "GE_100"));
        assertEquals(7, histogram.stream().mapToInt(FiscalStatistics.BucketCount::count).sum());
    }

    private static int count(List<FiscalStatistics.BucketCount> histogram, String code) {
        return histogram.stream().filter(bucket -> bucket.code().equals(code)).findFirst().orElseThrow().count();
    }
}
