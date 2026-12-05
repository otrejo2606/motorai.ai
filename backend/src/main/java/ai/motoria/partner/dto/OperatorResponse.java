package ai.motoria.partner.dto;

import java.time.Instant;
import java.util.UUID;

public record OperatorResponse(
        UUID userId,
        boolean active,
        Instant createdAt) {
}
