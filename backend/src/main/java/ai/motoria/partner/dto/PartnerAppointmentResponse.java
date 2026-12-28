package ai.motoria.partner.dto;

import ai.motoria.partner.domain.AppointmentStatus;
import ai.motoria.partner.domain.PartnerOffering;

import java.time.Instant;
import java.util.UUID;

/**
 * Appointment as the partner operator sees it (no seller data). The vehicle fields (plate, brand, model, year) are the
 * same ones the capture session shows, so the operator can tell the day's bookings apart; null when unknown.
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
        Instant completedAt,
        String plate,
        String brand,
        String model,
        String year) {
}
