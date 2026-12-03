package ai.motoria.appointment.dto;

import ai.motoria.appointment.domain.AppointmentStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Appointment for the buyer, the seller or the backoffice (add-citas-y-compraventa, design D8).
 * <ul>
 *     <li>{@code viewerRole}: BUYER, SELLER or MOTORIA;</li>
 *     <li>{@code sellerContact} and {@code buyerContact}: a party only gets the other party's contact, and only while the
 *     status shares it (CONFIRMED or COMPLETED); the backoffice gets both to coordinate the visit. Null otherwise.</li>
 * </ul>
 */
public record AppointmentResponse(
        UUID id,
        UUID listingId,
        String listingTitle,
        SafePointResponse safePoint,
        Instant startsAt,
        Instant endsAt,
        AppointmentStatus status,
        Instant proposedStartsAt,
        Instant proposedEndsAt,
        String cancellationReason,
        String viewerRole,
        ContactResponse sellerContact,
        ContactResponse buyerContact,
        Instant statusChangedAt,
        Instant createdAt) {
}
