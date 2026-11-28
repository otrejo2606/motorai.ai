package ai.motoria.notary.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.DayOfWeek;

/**
 * One opening slot, times as HH:mm (00:00 to 23:59).
 */
public record OfficeHoursDto(
        @NotNull DayOfWeek day,
        @NotNull @Pattern(regexp = "([01][0-9]|2[0-3]):[0-5][0-9]") String opensAt,
        @NotNull @Pattern(regexp = "([01][0-9]|2[0-3]):[0-5][0-9]") String closesAt) {
}
