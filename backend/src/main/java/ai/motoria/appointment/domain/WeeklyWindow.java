package ai.motoria.appointment.domain;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.Optional;

/**
 * A weekly time range in the local time of Costa Rica: a seller availability window or the opening hours of a safe
 * point (add-citas-y-compraventa, design D5). Safe points store it in jsonb as the text "MONDAY 08:00 17:00", like the
 * office hours of the notaries.
 */
public record WeeklyWindow(DayOfWeek day, LocalTime startsAt, LocalTime endsAt) {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public WeeklyWindow {
        Objects.requireNonNull(day);
        Objects.requireNonNull(startsAt);
        Objects.requireNonNull(endsAt);
    }

    public boolean isValidRange() {
        return startsAt.isBefore(endsAt);
    }

    public boolean overlaps(WeeklyWindow other) {
        return day == other.day && startsAt.isBefore(other.endsAt) && other.startsAt.isBefore(endsAt);
    }

    public String toStored() {
        return day.name() + " " + format(startsAt) + " " + format(endsAt);
    }

    public static String format(LocalTime time) {
        return TIME.format(time);
    }

    /**
     * @return the time "HH:mm", or empty when it is not readable
     */
    public static Optional<LocalTime> parseTime(String value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalTime.parse(value.trim(), TIME));
        } catch (DateTimeException exception) {
            return Optional.empty();
        }
    }

    /**
     * @return the window, or empty when the stored text is not readable (it is then ignored)
     */
    public static Optional<WeeklyWindow> fromStored(String stored) {
        if (stored == null) {
            return Optional.empty();
        }
        String[] parts = stored.trim().split(" ");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            DayOfWeek day = DayOfWeek.valueOf(parts[0]);
            Optional<LocalTime> start = parseTime(parts[1]);
            Optional<LocalTime> end = parseTime(parts[2]);
            if (start.isEmpty() || end.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new WeeklyWindow(day, start.get(), end.get()));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
