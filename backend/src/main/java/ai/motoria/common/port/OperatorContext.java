package ai.motoria.common.port;

import java.util.UUID;

/**
 * What the capture rules need about the partner of an appointment.
 *
 * @param appointmentStatus      BOOKED, CHECKED_IN, COMPLETED, CANCELLED or NO_SHOW
 * @param mechanicalCheckOffered the partner offers the MECHANICAL_CHECK service
 */
public record OperatorContext(
        UUID partnerId,
        String partnerName,
        double latitude,
        double longitude,
        int geofenceRadiusMeters,
        String appointmentStatus,
        boolean mechanicalCheckOffered) {
}
