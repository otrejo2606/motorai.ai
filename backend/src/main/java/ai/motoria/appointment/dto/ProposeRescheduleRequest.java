package ai.motoria.appointment.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/**
 * Motoria proposes another free slot of the same listing and safe point.
 */
public record ProposeRescheduleRequest(@NotNull Instant startsAt) {
}
