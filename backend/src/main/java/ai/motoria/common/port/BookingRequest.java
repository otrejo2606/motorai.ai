package ai.motoria.common.port;

import java.time.Instant;
import java.util.UUID;

/**
 * @param service PHOTO_SESSION or MECHANICAL_CHECK (the partner must offer it)
 */
public record BookingRequest(
        UUID partnerId,
        UUID inspectionId,
        UUID sellerId,
        UUID vehicleId,
        Instant startsAt,
        String service) {
}
