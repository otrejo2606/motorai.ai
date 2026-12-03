package ai.motoria.appointment.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

/**
 * The buyer asks to see the vehicle at a safe point in one of the free slots ({@code startsAt} as returned by the slot
 * list).
 */
public record CreateAppointmentRequest(
        @NotNull UUID listingId,
        @NotNull UUID safePointId,
        @NotNull Instant startsAt) {
}
