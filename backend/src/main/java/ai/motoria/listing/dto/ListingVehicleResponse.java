package ai.motoria.listing.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Registry block of a listing. Public viewers do not get VIN nor engine number; owner data is never included.
 * {@code registryDataVisible} is false for the owner of a draft whose vehicle's registry data is someone else's: no
 * attributes, encumbrance block nor registry date (security re-check, R1).
 */
public record ListingVehicleResponse(
        UUID id,
        String countryCode,
        String status,
        boolean transferBlocked,
        String transferBlockedReason,
        Instant registryCheckedAt,
        List<ListingVehicleAttributeResponse> attributes,
        boolean registryDataVisible) {
}
