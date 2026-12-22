package ai.motoria.exchangerate.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Daily rates in memory, with the rules of add-tipo-cambio-bccr (design D3): a day without a rate (a gap, or a date
 * the BCCR has not published) takes the last rate before it; variations compare the rate in force today with the one
 * in force N days before.
 */
public final class RateHistory {

    /** One stored day. */
    public record Point(LocalDate date, BigDecimal buy, BigDecimal sell, RateSource source) {

        public BigDecimal value(RateSide side) {
            return side == RateSide.BUY ? buy : sell;
        }
    }

    /**
     * @param days    how far back (1, 7, 30)
     * @param past    the rate in force {@code days} before; null when the history does not reach that far
     * @param change  today minus past, colones; null without {@code past}
     * @param percent change over past, in percent with 2 decimals; null without {@code past}
     */
    public record Variation(int days, BigDecimal past, BigDecimal change, BigDecimal percent) {
    }

    /** A day of the chart series, with the rate in force that day (carried forward on gaps). */
    public record SeriesPoint(LocalDate date, BigDecimal rate) {
    }

    private final TreeMap<LocalDate, Point> byDate = new TreeMap<>();

    private RateHistory(Collection<Point> points) {
        for (Point point : points) {
            byDate.put(point.date(), point);
        }
    }

    public static RateHistory of(Collection<Point> points) {
        return new RateHistory(points);
    }

    public boolean isEmpty() {
        return byDate.isEmpty();
    }

    /** The rate in force on {@code day}: the one of that date or, if missing, the last one before it. */
    public Optional<Point> on(LocalDate day) {
        Map.Entry<LocalDate, Point> entry = byDate.floorEntry(day);
        return entry == null ? Optional.empty() : Optional.of(entry.getValue());
    }

    public Variation variation(LocalDate today, int days, RateSide side) {
        Optional<Point> now = on(today);
        Optional<Point> past = on(today.minusDays(days));
        if (now.isEmpty() || past.isEmpty()) {
            return new Variation(days, null, null, null);
        }
        BigDecimal pastValue = past.get().value(side);
        BigDecimal change = now.get().value(side).subtract(pastValue);
        BigDecimal percent = pastValue.signum() == 0 ? null
                : change.multiply(BigDecimal.valueOf(100)).divide(pastValue, 2, RoundingMode.HALF_UP);
        return new Variation(days, pastValue, change, percent);
    }

    /** The last {@code days} days up to today (oldest first); days before the first stored rate are left out. */
    public List<SeriesPoint> series(LocalDate today, int days, RateSide side) {
        List<SeriesPoint> series = new ArrayList<>();
        for (int offset = days - 1; offset >= 0; offset--) {
            LocalDate day = today.minusDays(offset);
            on(day).ifPresent(point -> series.add(new SeriesPoint(day, point.value(side))));
        }
        return series;
    }
}
