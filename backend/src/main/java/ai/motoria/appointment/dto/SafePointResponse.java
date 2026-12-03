package ai.motoria.appointment.dto;

import ai.motoria.appointment.domain.Province;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SafePointResponse(
        UUID id,
        String name,
        Province province,
        String canton,
        String address,
        List<WeeklyWindowDto> openingHours,
        boolean active,
        Instant updatedAt) {
}
