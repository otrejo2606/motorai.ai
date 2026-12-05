package ai.motoria.common.port;

import java.time.Instant;
import java.util.UUID;

/**
 * Inspection appointment with an allied partner (add-inspeccion-ia-certificacion, module partner, table
 * partner.appointment). Not the buyer and seller appointment at a safe point of add-citas-y-compraventa
 * ({@link AppointmentSnapshot}, module appointment): different modules, tables and statuses.
 *
 * @param status BOOKED, CHECKED_IN, COMPLETED, CANCELLED or NO_SHOW
 */
public record PartnerAppointmentSnapshot(
        UUID id,
        UUID partnerId,
        String partnerName,
        UUID inspectionId,
        Instant startsAt,
        Instant endsAt,
        String status) {
}
