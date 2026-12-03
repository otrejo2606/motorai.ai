package ai.motoria.appointment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * Weekly availability of the seller for one listing and the blocked dates; replaces what was stored.
 */
public record AvailabilityRequest(
        @NotNull @Size(max = 28) List<@NotNull @Valid WeeklyWindowDto> windows,
        @NotNull @Size(max = 60) List<@NotNull LocalDate> blockedDates) {
}
