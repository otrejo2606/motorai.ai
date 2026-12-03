package ai.motoria.appointment.dto;

import java.util.List;
import java.util.UUID;

/**
 * Free slots of a listing at a safe point for the next days (the portal shows them in the zone).
 */
public record AvailableSlotsResponse(
        UUID listingId,
        UUID safePointId,
        String zone,
        int slotMinutes,
        List<SlotResponse> slots) {
}
