package ai.motoria.exchangerate.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-tipo-cambio-bccr D3: rate in force with gaps carried forward, variations and the chart series. */
class RateHistoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);

    private static RateHistory.Point point(LocalDate date, String sell) {
        return new RateHistory.Point(date, new BigDecimal(sell).subtract(BigDecimal.TEN), new BigDecimal(sell),
                RateSource.BCCR);
    }

    @Test
    void aMissingDayTakesTheLastRateBeforeIt() {
        RateHistory history = RateHistory.of(List.of(point(TODAY.minusDays(3), "505.00"), point(TODAY.minusDays(1), "506.00")));
        assertEquals(TODAY.minusDays(1), history.on(TODAY).orElseThrow().date());
        assertEquals(TODAY.minusDays(3), history.on(TODAY.minusDays(2)).orElseThrow().date());
        assertTrue(history.on(TODAY.minusDays(4)).isEmpty());
    }

    @Test
    void variationsCompareTheRateInForceTodayWithTheOneNDaysBefore() {
        List<RateHistory.Point> points = new ArrayList<>();
        points.add(point(TODAY.minusDays(30), "500.00"));
        points.add(point(TODAY.minusDays(7), "510.00"));
        points.add(point(TODAY.minusDays(1), "512.00"));
        points.add(point(TODAY, "507.50"));
        RateHistory history = RateHistory.of(points);

        RateHistory.Variation day = history.variation(TODAY, 1, RateSide.SELL);
        assertEquals(new BigDecimal("-4.50"), day.change());
        assertEquals(new BigDecimal("-0.88"), day.percent());

        RateHistory.Variation month = history.variation(TODAY, 30, RateSide.SELL);
        assertEquals(new BigDecimal("500.00"), month.past());
        assertEquals(new BigDecimal("7.50"), month.change());
        assertEquals(new BigDecimal("1.50"), month.percent());

        RateHistory.Variation buyWeek = history.variation(TODAY, 7, RateSide.BUY);
        assertEquals(new BigDecimal("-2.50"), buyWeek.change());
    }

    @Test
    void withoutHistoryThatFarBackTheVariationIsEmpty() {
        RateHistory history = RateHistory.of(List.of(point(TODAY.minusDays(2), "505")));
        RateHistory.Variation month = history.variation(TODAY, 30, RateSide.SELL);
        assertNull(month.past());
        assertNull(month.change());
        assertNull(month.percent());
    }

    @Test
    void theSeriesCoversEveryDayFromTheFirstRateCarryingGapsForward() {
        RateHistory history = RateHistory.of(List.of(point(TODAY.minusDays(40), "500"), point(TODAY.minusDays(10), "505"),
                point(TODAY.minusDays(8), "506")));
        List<RateHistory.SeriesPoint> series = history.series(TODAY, 30, RateSide.SELL);
        assertEquals(30, series.size());
        assertEquals(TODAY.minusDays(29), series.get(0).date());
        assertEquals(new BigDecimal("500"), series.get(0).rate());
        assertEquals(new BigDecimal("505"), series.get(20).rate());
        assertEquals(new BigDecimal("506"), series.get(29).rate());

        RateHistory recent = RateHistory.of(List.of(point(TODAY.minusDays(2), "505")));
        assertEquals(3, recent.series(TODAY, 30, RateSide.SELL).size());
    }
}
