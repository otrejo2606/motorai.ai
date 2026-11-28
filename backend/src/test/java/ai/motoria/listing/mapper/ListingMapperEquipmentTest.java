package ai.motoria.listing.mapper;

import ai.motoria.listing.domain.BodyType;
import ai.motoria.listing.domain.CargoBodyType;
import ai.motoria.listing.domain.DeclaredEquipment;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.TechnicalSpecs;
import ai.motoria.listing.domain.TrustLevel;
import ai.motoria.listing.domain.VehicleFeature;
import ai.motoria.listing.dto.ListingEquipmentResponse;
import ai.motoria.listing.dto.ListingResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListingMapperEquipmentTest {

    private final ListingMapper mapper = new ListingMapper() {
    };

    @Test
    void responseShouldCarryTheDeclaredEquipmentInCatalogOrder() {
        Listing listing = newListing();
        listing.applyVehicleData("TOYOTA", "HILUX", 2020, Fuel.DIESEL, TrustLevel.NONE);
        listing.updateEquipment(new DeclaredEquipment(
                List.of(VehicleFeature.TACHOGRAPH, VehicleFeature.AIR_CONDITIONING), "Winch", true, null,
                new TechnicalSpecs(BodyType.PICKUP, null, null, CargoBodyType.OPEN_BED, 1000, 2, null, 4, 5, null, null,
                        2400, 4, null, null)));

        ListingResponse response = mapper.toResponse(listing, null, false);
        ListingEquipmentResponse equipment = response.equipment();

        assertEquals(List.of(VehicleFeature.AIR_CONDITIONING, VehicleFeature.TACHOGRAPH), equipment.features());
        assertEquals("Winch", equipment.featuresExtra());
        assertEquals(Boolean.TRUE, equipment.taxPaid());
        assertNull(equipment.inspectionCurrent());
        assertEquals(BodyType.PICKUP, equipment.bodyType());
        assertEquals(CargoBodyType.OPEN_BED, equipment.cargoBodyType());
        assertEquals(1000, equipment.cargoCapacityKg());
        assertEquals(2400, equipment.engineDisplacementCc());
        assertTrue(equipment.commercialApplies());
        assertFalse(equipment.electricApplies());
    }

    @Test
    void anUndeclaredBlockShouldBeEmptyAndNull() {
        Listing listing = newListing();
        listing.applyVehicleData("NISSAN", "LEAF", 2022, Fuel.ELECTRIC, TrustLevel.NONE);

        ListingEquipmentResponse equipment = mapper.toResponse(listing, null, true).equipment();

        assertEquals(List.of(), equipment.features());
        assertNull(equipment.taxPaid());
        assertNull(equipment.bodyType());
        assertFalse(equipment.commercialApplies());
        assertTrue(equipment.electricApplies());
    }

    private static Listing newListing() {
        return Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Title", "Description",
                BigDecimal.valueOf(10000), "CRC", 15000);
    }
}
