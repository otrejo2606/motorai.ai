package ai.motoria.bluebook.domain;

import ai.motoria.common.port.ListingBluebookPort.Observation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** add-bluebook: percentiles, outliers, rounding, variation and the figures of a group in colones. */
class BluebookMathTest {

    private static final BigDecimal RATE = new BigDecimal("500");

    private static List<BigDecimal> prices(long... values) {
        List<BigDecimal> list = new ArrayList<>();
        for (long value : values) {
            list.add(BigDecimal.valueOf(value));
        }
        return BluebookMath.sorted(list);
    }

    private static BigDecimal toColones(BigDecimal amount, String currency) {
        return "USD".equals(currency) ? amount.multiply(RATE) : null;
    }

    private static Observation car(String price, String currency, Integer km) {
        return new Observation("TOYOTA", "TOYOTA.HILUX", "Toyota", "Hilux", 2018, "CAR", new BigDecimal(price),
                currency, km);
    }

    @Test
    void percentilesInterpolateBetweenTheClosestRanks() {
        List<BigDecimal> sorted = prices(10, 20, 30, 40, 50);
        assertEquals(new BigDecimal("30"), BluebookMath.median(sorted));
        assertEquals(new BigDecimal("14"), BluebookMath.percentile(sorted, 0.10));
        assertEquals(new BigDecimal("46"), BluebookMath.percentile(sorted, 0.90));
        assertEquals(new BigDecimal("25"), BluebookMath.median(prices(10, 20, 30, 40)));
        assertEquals(new BigDecimal("30"), BluebookMath.average(sorted));
        assertNull(BluebookMath.median(List.of()));
        assertNull(BluebookMath.average(List.of()));
    }

    @Test
    void aPriceWithAZeroMoreOrLessIsDroppedOnlyWithEnoughPrices() {
        List<BigDecimal> sorted = prices(1_150_000, 10_500_000, 11_000_000, 11_500_000, 12_000_000, 118_000_000);
        assertEquals(prices(10_500_000, 11_000_000, 11_500_000, 12_000_000),
                BluebookMath.withoutOutliers(sorted, 4, 5));
        // Fewer prices than the minimum: there is no reliable median, nothing is dropped.
        assertEquals(sorted, BluebookMath.withoutOutliers(sorted, 4, 7));
        assertEquals(sorted, BluebookMath.withoutOutliers(sorted, 1, 5));
    }

    @Test
    void publicFiguresAreRoundedAndTheVariationHasOneDecimal() {
        assertEquals(new BigDecimal("11457000"), BluebookMath.round(new BigDecimal("11456789"), 1000));
        assertEquals(new BigDecimal("11456789"), BluebookMath.round(new BigDecimal("11456789"), 1));
        assertEquals(new BigDecimal("-4.2"), BluebookMath.changePercent(new BigDecimal("11500000"),
                new BigDecimal("12000000")));
        assertEquals(new BigDecimal("5.0"), BluebookMath.changePercent(new BigDecimal("105"), new BigDecimal("100")));
        assertNull(BluebookMath.changePercent(new BigDecimal("105"), null));
        assertNull(BluebookMath.changePercent(new BigDecimal("105"), BigDecimal.ZERO));
    }

    @Test
    void dollarsAreConvertedToColonesAndUnknownCurrenciesLeftOut() {
        List<Observation> group = List.of(car("10000000", "CRC", 100_000), car("11000000", "CRC", 120_000),
                car("24000", "USD", 90_000), car("9000", "EUR", 80_000), car("12500000", "CRC", null));

        GroupFigures figures = GroupFigures.of(group, BluebookMathTest::toColones, 4, 5);

        assertEquals(5, figures.activeCount());
        assertEquals(4, figures.pricedCount());
        assertEquals(1, figures.usdCount());
        assertEquals(0, figures.excluded());
        // 10.0, 11.0, 12.0 (USD 24 000 x 500) and 12.5 million.
        assertEquals(new BigDecimal("11500000"), figures.median());
        assertEquals(new BigDecimal("11375000"), figures.average());
        assertEquals(new BigDecimal("10300000"), figures.p10());
        assertEquals(new BigDecimal("12350000"), figures.p90());
        assertEquals(95_000, figures.mileageMedian());
    }

    @Test
    void outliersDoNotMoveTheFiguresOfAGroup() {
        List<Observation> group = new ArrayList<>(IntStream.range(0, 6)
                .mapToObj(index -> car(String.valueOf(10_000_000 + index * 400_000), "CRC", 100_000)).toList());
        group.add(car("1100000", "CRC", 100_000));

        GroupFigures figures = GroupFigures.of(group, BluebookMathTest::toColones, 4, 5);

        assertEquals(7, figures.activeCount());
        assertEquals(6, figures.pricedCount());
        assertEquals(1, figures.excluded());
        assertEquals(new BigDecimal("11000000"), figures.median());
    }

    @Test
    void anEmptyGroupHasNoFigures() {
        GroupFigures figures = GroupFigures.of(List.of(), BluebookMathTest::toColones, 4, 5);
        assertEquals(0, figures.pricedCount());
        assertNull(figures.median());
        assertNull(figures.mileageMedian());
    }

    @Test
    void theSampleLevelGrowsWithTheListings() {
        assertEquals(SampleLevel.LOW, SampleLevel.of(5, 15, 40));
        assertEquals(SampleLevel.MEDIUM, SampleLevel.of(15, 15, 40));
        assertEquals(SampleLevel.HIGH, SampleLevel.of(40, 15, 40));
    }
}
