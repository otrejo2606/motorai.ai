package ai.motoria.appointment.dto;

/**
 * Contact of a party, shared only when the appointment is confirmed (design D8).
 */
public record ContactResponse(String fullName, String phone, String email) {
}
