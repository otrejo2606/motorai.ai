package ai.motoria.partner.dto;

import ai.motoria.partner.domain.AppointmentStatus;
import ai.motoria.partner.domain.PartnerOffering;

import java.time.Instant;
import java.util.UUID;

/**
 * Appointment as the partner operator sees it (no seller data).
 */
public record PartnerAppointmentResponse(
        UUID id,
        UUID partnerId,
        String partnerName,
        UUID inspectionId,
        Instant startsAt,
        Instant endsAt,
        PartnerOffering service,
        AppointmentStatus status,
        Instant checkedInAt,
        Instant completedAt) {
}
