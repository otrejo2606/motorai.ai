package ai.motoria.appointment.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional for the buyer and the seller; required when Motoria cancels (APPOINTMENT_REASON_REQUIRED).
 */
public record CancelAppointmentRequest(@Size(max = 500) String reason) {
}
