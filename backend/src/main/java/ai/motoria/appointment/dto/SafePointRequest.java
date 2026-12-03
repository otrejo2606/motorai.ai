package ai.motoria.appointment.dto;

import ai.motoria.appointment.domain.Province;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Create or update a safe point (ADMIN). No coordinates (add-citas-y-compraventa, design D2).
 */
public record SafePointRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull Province province,
        @NotBlank @Size(max = 80) String canton,
        @NotBlank @Size(max = 500) String address,
        @NotNull @Size(max = 28) List<@NotNull @Valid WeeklyWindowDto> openingHours,
        @NotNull Boolean active) {
}
