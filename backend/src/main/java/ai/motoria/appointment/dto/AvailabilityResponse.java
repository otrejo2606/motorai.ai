package ai.motoria.appointment.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * @param zone        time zone of the windows (America/Costa_Rica)
 * @param slotMinutes length of each visit slot
 */
public record AvailabilityResponse(
        UUID listingId,
        List<WeeklyWindowDto> windows,
        List<LocalDate> blockedDates,
        String zone,
        int slotMinutes) {
}
