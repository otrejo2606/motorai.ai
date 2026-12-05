package ai.motoria.partner.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Free slots of a partner on a date; {@code zone} is the partner's time zone.
 */
public record AvailabilityResponse(
        UUID partnerId,
        LocalDate date,
        String zone,
        List<Slot> slots) {

    public record Slot(
            Instant startsAt,
            Instant endsAt,
            int remaining) {
    }
}
