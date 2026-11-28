package ai.motoria.notary.domain;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.Optional;

/**
 * One opening time slot of the office: a day and a time range (local time of Costa Rica). Stored in the jsonb list
 * office_hours as the text "MONDAY 08:00 17:00" (the same list of strings pattern as listing.vehicle_features), so the
 * entity needs no JSON object mapping.
 */
public record OfficeHours(DayOfWeek day, LocalTime opensAt, LocalTime closesAt) {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public OfficeHours {
        Objects.requireNonNull(day);
        Objects.requireNonNull(opensAt);
        Objects.requireNonNull(closesAt);
    }

    public boolean isValidRange() {
        return opensAt.isBefore(closesAt);
    }

    public String toStored() {
        return day.name() + " " + TIME.format(opensAt) + " " + TIME.format(closesAt);
    }

    /**
     * @return the slot, or empty when the stored text is not readable (it is then ignored)
     */
    public static Optional<OfficeHours> fromStored(String stored) {
        if (stored == null) {
            return Optional.empty();
        }
        String[] parts = stored.trim().split(" ");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            return Optional.of(new OfficeHours(DayOfWeek.valueOf(parts[0]), LocalTime.parse(parts[1], TIME),
                    LocalTime.parse(parts[2], TIME)));
        } catch (IllegalArgumentException | DateTimeException exception) {
            return Optional.empty();
        }
    }
}
