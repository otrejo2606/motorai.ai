package ai.motoria.listing.mapper;

import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The vehicle id opens the vehicle record: only the owner and the backoffice receive it. */
class ListingMapperVehicleIdTest {

    private final ListingMapper mapper = new ListingMapper() {
    };

    @Test
    void publicViewsShouldNotCarryTheVehicleId() {
        UUID vehicleId = UUID.randomUUID();
        Listing listing = Listing.create(UUID.randomUUID(), vehicleId, "CR", ListingCategory.CAR, "Title", "Description",
                BigDecimal.valueOf(10000), "CRC", 15000);

        assertNull(mapper.toResponse(listing, null, false).vehicleId());
        assertNull(mapper.toSummary(listing).vehicleId());
        assertEquals(vehicleId, mapper.toResponse(listing, null, true).vehicleId());
        assertEquals(vehicleId, mapper.toSummary(listing, true).vehicleId());
    }
}
