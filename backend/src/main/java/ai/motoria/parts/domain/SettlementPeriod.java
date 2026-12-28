package ai.motoria.parts.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A settlement period of the stores (add-marketplace-accesorios): a half month («2026-11-1» is days 1-15, «2026-11-2»
 * days 16 to the end) or a whole month («2026-11»), in the time zone of Costa Rica.
 */
public record SettlementPeriod(YearMonth month, int half) {

    private static final Pattern TEXT = Pattern.compile("^(\\d{4}-\\d{2})(?:-([12]))?$");

    public SettlementPeriod {
        if (month == null || half < 0 || half > 2) {
            throw new IllegalArgumentException("period");
        }
    }

    public static SettlementPeriod parse(String text) {
        Matcher matcher = text == null ? null : TEXT.matcher(text.strip());
        if (matcher == null || !matcher.matches()) {
            throw new IllegalArgumentException("period");
        }
        try {
            YearMonth month = YearMonth.parse(matcher.group(1));
            return new SettlementPeriod(month, matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2)));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("period");
        }
    }

    /** The period that contains a day. */
    public static SettlementPeriod of(LocalDate day, boolean semimonthly) {
        YearMonth month = YearMonth.from(day);
        return new SettlementPeriod(month, semimonthly ? (day.getDayOfMonth() <= 15 ? 1 : 2) : 0);
    }

    /** The last closed period before a day. */
    public static SettlementPeriod lastClosed(LocalDate today, boolean semimonthly) {
        return of(today, semimonthly).previous();
    }

    public boolean semimonthly() {
        return half != 0;
    }

    public LocalDate firstDay() {
        return half == 2 ? month.atDay(16) : month.atDay(1);
    }

    public LocalDate lastDay() {
        return half == 1 ? month.atDay(15) : month.atEndOfMonth();
    }

    /** First instant after the period. */
    public Instant end(ZoneId zone) {
        return lastDay().plusDays(1).atStartOfDay(zone).toInstant();
    }

    public SettlementPeriod previous() {
        return switch (half) {
            case 0 -> new SettlementPeriod(month.minusMonths(1), 0);
            case 1 -> new SettlementPeriod(month.minusMonths(1), 2);
            default -> new SettlementPeriod(month, 1);
        };
    }

    /** Whether the period ended before a day (only closed periods are settled). */
    public boolean closedOn(LocalDate today) {
        return lastDay().isBefore(today);
    }

    @Override
    public String toString() {
        return half == 0 ? month.toString() : month + "-" + half;
    }
}
