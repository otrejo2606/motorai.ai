package ai.motoria.appointment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.DayOfWeek;

/**
 * A weekly window in the time of Costa Rica: day and "HH:mm" start and end (end after start).
 */
public record WeeklyWindowDto(
        @NotNull DayOfWeek day,
        @NotNull @Pattern(regexp = "[0-2][0-9]:[0-5][0-9]") String startsAt,
        @NotNull @Pattern(regexp = "[0-2][0-9]:[0-5][0-9]") String endsAt) {
}
