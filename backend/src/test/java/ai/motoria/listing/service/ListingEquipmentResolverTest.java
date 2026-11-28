package ai.motoria.listing.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.domain.BodyType;
import ai.motoria.listing.domain.CabType;
import ai.motoria.listing.domain.CargoBodyType;
import ai.motoria.listing.domain.DeclaredEquipment;
import ai.motoria.listing.domain.Drivetrain;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.InteriorColor;
import ai.motoria.listing.domain.VehicleColor;
import ai.motoria.listing.domain.VehicleFeature;
import ai.motoria.listing.domain.VehicleOrigin;
import ai.motoria.listing.domain.VehicleUsage;
import ai.motoria.listing.dto.ListingEquipmentRequest;
import ai.motoria.listing.exception.ListingErrorCodes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ListingEquipmentResolverTest {

    @Test
    void resolveShouldParseEveryCatalogValue() {
        ListingEquipmentRequest request = new ListingEquipmentRequest(
                List.of("TACHOGRAPH", "AIR_CONDITIONING"), "Winch", true, false,
                "PICKUP", "FOUR_WD", "COMMERCIAL_LIGHT_CARGO", "OPEN_BED", 1000, 2, "DOUBLE", 4, 5,
                "SILVER", "BLACK", 2400, 4, "AGENCY", null);

        DeclaredEquipment equipment = ListingEquipmentResolver.resolve(request, Fuel.DIESEL);

        assertEquals(List.of(VehicleFeature.AIR_CONDITIONING, VehicleFeature.TACHOGRAPH), equipment.features());
        assertEquals("Winch", equipment.featuresExtra());
        assertEquals(Boolean.TRUE, equipment.taxPaid());
        assertEquals(Boolean.FALSE, equipment.inspectionCurrent());
        assertEquals(BodyType.PICKUP, equipment.specs().bodyType());
        assertEquals(Drivetrain.FOUR_WD, equipment.specs().drivetrain());
        assertEquals(VehicleUsage.COMMERCIAL_LIGHT_CARGO, equipment.specs().usage());
        assertEquals(CargoBodyType.OPEN_BED, equipment.specs().cargoBodyType());
        assertEquals(1000, equipment.specs().cargoCapacityKg());
        assertEquals(CabType.DOUBLE, equipment.specs().cabType());
        assertEquals(VehicleColor.SILVER, equipment.specs().exteriorColor());
        assertEquals(InteriorColor.BLACK, equipment.specs().interiorColor());
        assertEquals(VehicleOrigin.AGENCY, equipment.specs().origin());
    }

    @Test
    void blankValuesShouldMeanNotDeclared() {
        ListingEquipmentRequest request = new ListingEquipmentRequest(
                null, " ", null, null, "", " ", null, null, null, null, null, null, null, null, null, null, null, null, null);

        DeclaredEquipment equipment = ListingEquipmentResolver.resolve(request, null);

        assertEquals(List.of(), equipment.features());
        assertNull(equipment.featuresExtra());
        assertNull(equipment.specs().bodyType());
        assertNull(equipment.specs().drivetrain());
    }

    @Test
    void unknownSingleChoiceValuesShouldBeRejectedWithTheFieldNames() {
        ListingEquipmentRequest request = new ListingEquipmentRequest(
                List.of(), null, null, null, "SPACESHIP", "SIX_BY_SIX", null, null, null, null, null, null, null,
                "PLAID", null, null, null, "MARS", null);

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingEquipmentResolver.resolve(request, Fuel.GASOLINE));

        assertEquals(ListingErrorCodes.LISTING_SPEC_VALUE_UNKNOWN, exception.getCode());
        assertEquals(400, exception.getStatus());
        assertEquals(List.of("bodyType", "drivetrain", "exteriorColor", "origin"), exception.getDetails());
    }

    @Test
    void unknownFeatureCodesShouldBeRejected() {
        ListingEquipmentRequest request = new ListingEquipmentRequest(
                List.of("RADIO", "WARP_DRIVE"), null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null);

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingEquipmentResolver.resolve(request, Fuel.GASOLINE));

        assertEquals(ListingErrorCodes.LISTING_FEATURE_UNKNOWN, exception.getCode());
        assertEquals(List.of("WARP_DRIVE"), exception.getDetails());
    }

    @Test
    void cargoDataOnASedanShouldBeRejected() {
        ListingEquipmentRequest request = new ListingEquipmentRequest(
                List.of(), null, null, null, "SEDAN", null, "PRIVATE", "FLATBED", null, null, null, null, null,
                null, null, null, null, null, null);

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingEquipmentResolver.resolve(request, Fuel.GASOLINE));

        assertEquals(ListingErrorCodes.LISTING_SPEC_NOT_APPLICABLE, exception.getCode());
        assertEquals(List.of("cargoBodyType"), exception.getDetails());
    }

    @Test
    void electricRangeShouldBeAcceptedForAPlugInHybrid() {
        ListingEquipmentRequest request = new ListingEquipmentRequest(
                List.of("DC_FAST_CHARGING"), null, null, null, "SUV", null, null, null, null, null, null, null, null,
                null, null, null, null, null, 60);

        DeclaredEquipment equipment = ListingEquipmentResolver.resolve(request, Fuel.PLUG_IN_HYBRID);

        assertEquals(60, equipment.specs().electricRangeKm());
        assertEquals(List.of(VehicleFeature.DC_FAST_CHARGING), equipment.features());
    }
}
