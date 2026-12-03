package ai.motoria.appointment.dto;

import java.time.Instant;

public record SlotResponse(Instant startsAt, Instant endsAt) {
}
