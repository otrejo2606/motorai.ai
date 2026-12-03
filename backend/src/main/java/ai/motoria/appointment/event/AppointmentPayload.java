package ai.motoria.appointment.event;

import ai.motoria.appointment.domain.AppointmentStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * No personal data: a future consumer reads the contacts it needs with the ids.
 */
public record AppointmentPayload(
        UUID appointmentId,
        UUID listingId,
        UUID vehicleId,
        UUID buyerId,
        UUID sellerId,
        UUID safePointId,
        AppointmentStatus status,
        Instant startsAt,
        Instant endsAt,
        Instant proposedStartsAt) {
}
