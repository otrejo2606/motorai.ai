package ai.motoria.common.port;

import java.time.Instant;
import java.util.UUID;

/**
 * Read model of an appointment for other modules (no contact data).
 *
 * @param status one of the AppointmentStatus codes (REQUESTED, CONFIRMED, RESCHEDULE_PROPOSED, CANCELLED_BY_BUYER,
 *               CANCELLED_BY_SELLER, CANCELLED_BY_MOTORIA, COMPLETED, NO_SHOW)
 */
public record AppointmentSnapshot(
        UUID appointmentId,
        UUID listingId,
        UUID vehicleId,
        UUID sellerId,
        UUID buyerId,
        String status,
        Instant startsAt) {

    public static final String STATUS_COMPLETED = "COMPLETED";

    public boolean isCompleted() {
        return STATUS_COMPLETED.equals(status);
    }

    public boolean involves(UUID userId) {
        return userId != null && (userId.equals(sellerId) || userId.equals(buyerId));
    }
}
