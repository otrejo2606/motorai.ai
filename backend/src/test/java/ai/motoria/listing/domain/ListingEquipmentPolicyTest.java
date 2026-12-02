package ai.motoria.listing.domain;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.exception.ListingErrorCodes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListingEquipmentPolicyTest {

    @Test
    void commercialBlockShouldApplyToCommercialUseOrCargoBodies() {
        assertTrue(specs(BodyType.PICKUP, null).commercialApplies());
        assertTrue(specs(BodyType.TRUCK, null).commercialApplies());
        assertTrue(specs(BodyType.VAN, null).commercialApplies());
        assertTrue(specs(BodyType.MICROBUS, null).commercialApplies());
        assertTrue(specs(BodyType.SEDAN, VehicleUsage.RENTAL).commercialApplies());
        assertTrue(specs(null, VehicleUsage.COMMERCIAL_LIGHT_CARGO).commercialApplies());
        assertFalse(specs(BodyType.SEDAN, VehicleUsage.PRIVATE).commercialApplies());
        assertFalse(specs(BodyType.SUV, null).commercialApplies());
        assertFalse(TechnicalSpecs.EMPTY.commercialApplies());
    }

    @Test
    void electricBlockShouldApplyOnlyToElectricAndPlugInHybrid() {
        assertTrue(TechnicalSpecs.electricApplies(Fuel.ELECTRIC));
        assertTrue(TechnicalSpecs.electricApplies(Fuel.PLUG_IN_HYBRID));
        assertFalse(TechnicalSpecs.electricApplies(Fuel.HYBRID));
        assertFalse(TechnicalSpecs.electricApplies(Fuel.GASOLINE));
        assertFalse(TechnicalSpecs.electricApplies(null));
    }

    @Test
    void aCompletePickupShouldPass() {
        TechnicalSpecs specs = new TechnicalSpecs(BodyType.PICKUP, Drivetrain.FOUR_WD, VehicleUsage.COMMERCIAL_LIGHT_CARGO,
                CargoBodyType.REFRIGERATED, 1000, 2, CabType.SINGLE, 2, 3, VehicleColor.WHITE, InteriorColor.GRAY, 2500, 4,
                VehicleOrigin.AGENCY, null);
        DeclaredEquipment equipment = new DeclaredEquipment(
                List.of(VehicleFeature.REFRIGERATION_UNIT_WORKING, VehicleFeature.TACHOGRAPH, VehicleFeature.SINGLE_OWNER),
                null, true, true, specs);

        assertDoesNotThrow(() -> ListingEquipmentPolicy.check(equipment, Fuel.DIESEL));
    }

    @Test
    void numbersOutOfRangeShouldBeRejectedWithTheFieldNames() {
        TechnicalSpecs specs = new TechnicalSpecs(BodyType.TRUCK, null, null, null, 60001, 6, null, 1, 61, null, null,
                49, 17, null, null);

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingEquipmentPolicy.check(new DeclaredEquipment(List.of(), null, null, null, specs), Fuel.DIESEL));

        assertEquals(ListingErrorCodes.LISTING_SPEC_OUT_OF_RANGE, exception.getCode());
        assertEquals(List.of("cargoCapacityKg", "axles", "doors", "seats", "engineDisplacementCc", "cylinders"),
                exception.getDetails());
    }

    @Test
    void limitsShouldBeInclusive() {
        TechnicalSpecs low = new TechnicalSpecs(BodyType.TRUCK, null, null, null, 1, 2, null, 2, 1, null, null, 50, 1,
                null, 1);
        TechnicalSpecs high = new TechnicalSpecs(BodyType.TRUCK, null, null, null, 60000, 5, null, 5, 60, null, null,
                16000, 16, null, 1500);

        assertDoesNotThrow(() -> ListingEquipmentPolicy.check(new DeclaredEquipment(List.of(), null, null, null, low), Fuel.ELECTRIC));
        assertDoesNotThrow(() -> ListingEquipmentPolicy.check(new DeclaredEquipment(List.of(), null, null, null, high), Fuel.ELECTRIC));
    }

    @Test
    void commercialDataOnAPrivateSedanShouldBeRejected() {
        TechnicalSpecs specs = new TechnicalSpecs(BodyType.SEDAN, null, VehicleUsage.PRIVATE, CargoBodyType.CLOSED_BOX,
                500, 2, CabType.SINGLE, 4, 5, null, null, null, null, null, null);

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingEquipmentPolicy.check(new DeclaredEquipment(List.of(), null, null, null, specs), Fuel.GASOLINE));

        assertEquals(ListingErrorCodes.LISTING_SPEC_NOT_APPLICABLE, exception.getCode());
        assertEquals(List.of("cargoBodyType", "cargoCapacityKg", "axles", "cabType"), exception.getDetails());
    }

    @Test
    void electricRangeOnAGasolineVehicleShouldBeRejected() {
        TechnicalSpecs specs = new TechnicalSpecs(BodyType.SEDAN, null, null, null, null, null, null, null, null, null,
                null, null, null, null, 400);

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingEquipmentPolicy.check(new DeclaredEquipment(List.of(), null, null, null, specs), Fuel.GASOLINE));

        assertEquals(ListingErrorCodes.LISTING_SPEC_NOT_APPLICABLE, exception.getCode());
        assertEquals(List.of("electricRangeKm"), exception.getDetails());
    }

    @Test
    void togglesOutsideTheirBlockShouldBeRejectedWithTheCodes() {
        DeclaredEquipment equipment = new DeclaredEquipment(
                List.of(VehicleFeature.RADIO, VehicleFeature.TACHOGRAPH, VehicleFeature.DC_FAST_CHARGING),
                null, null, null, specs(BodyType.SEDAN, VehicleUsage.PRIVATE));

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingEquipmentPolicy.check(equipment, Fuel.GASOLINE));

        assertEquals(ListingErrorCodes.LISTING_FEATURE_NOT_APPLICABLE, exception.getCode());
        assertEquals(List.of("TACHOGRAPH", "DC_FAST_CHARGING"), exception.getDetails());
    }

    @Test
    void refrigerationUnitShouldRequireARefrigeratedBody() {
        TechnicalSpecs closedBox = new TechnicalSpecs(BodyType.TRUCK, null, null, CargoBodyType.CLOSED_BOX, null, null,
                null, null, null, null, null, null, null, null, null);

        assertFalse(ListingEquipmentPolicy.applies(VehicleFeature.REFRIGERATION_UNIT_WORKING, closedBox, Fuel.DIESEL));
        assertTrue(ListingEquipmentPolicy.applies(VehicleFeature.HYDRAULIC_LIFTGATE, closedBox, Fuel.DIESEL));
        assertTrue(ListingEquipmentPolicy.applies(VehicleFeature.BATTERY_WARRANTY, TechnicalSpecs.EMPTY, Fuel.ELECTRIC));
        assertTrue(ListingEquipmentPolicy.applies(VehicleFeature.TWO_KEYS, TechnicalSpecs.EMPTY, null));
    }

    @Test
    void cargoBedAccessoriesShouldRequireTheCommercialBlock() {
        TechnicalSpecs sedan = specs(BodyType.SEDAN, VehicleUsage.PRIVATE);
        TechnicalSpecs pickup = specs(BodyType.PICKUP, null);

        assertFalse(ListingEquipmentPolicy.applies(VehicleFeature.BEDLINER, sedan, Fuel.GASOLINE));
        assertFalse(ListingEquipmentPolicy.applies(VehicleFeature.BED_COVER, sedan, Fuel.GASOLINE));
        assertTrue(ListingEquipmentPolicy.applies(VehicleFeature.BEDLINER, pickup, Fuel.DIESEL));
        assertTrue(ListingEquipmentPolicy.applies(VehicleFeature.BED_COVER, pickup, Fuel.DIESEL));
    }

    @Test
    void otherAccessoriesShouldApplyToAnyVehicle() {
        TechnicalSpecs suv = specs(BodyType.SUV, VehicleUsage.PRIVATE);
        DeclaredEquipment equipment = new DeclaredEquipment(
                List.of(VehicleFeature.SNORKEL, VehicleFeature.WINCH, VehicleFeature.AMPLIFIER, VehicleFeature.SUBWOOFER,
                        VehicleFeature.TOW_HITCH, VehicleFeature.SIDE_STEPS),
                null, null, null, suv);

        assertDoesNotThrow(() -> ListingEquipmentPolicy.check(equipment, Fuel.GASOLINE));
        assertTrue(ListingEquipmentPolicy.applies(VehicleFeature.DASHCAM, TechnicalSpecs.EMPTY, null));
    }

    @Test
    void aBedlinerOnAPrivateSedanShouldBeRejectedWithTheCode() {
        DeclaredEquipment equipment = new DeclaredEquipment(List.of(VehicleFeature.SNORKEL, VehicleFeature.BEDLINER),
                null, null, null, specs(BodyType.SEDAN, VehicleUsage.PRIVATE));

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingEquipmentPolicy.check(equipment, Fuel.GASOLINE));

        assertEquals(ListingErrorCodes.LISTING_FEATURE_NOT_APPLICABLE, exception.getCode());
        assertEquals(List.of("BEDLINER"), exception.getDetails());
    }

    @Test
    void theWeightCardShouldRequireTheCommercialBlock() {
        assertTrue(ListingEquipmentPolicy.applies(VehicleFeature.WEIGHT_CARD_CURRENT, specs(BodyType.TRUCK, null), Fuel.DIESEL));
        assertTrue(ListingEquipmentPolicy.applies(VehicleFeature.WEIGHT_CARD_CURRENT,
                specs(BodyType.SEDAN, VehicleUsage.RENTAL), Fuel.GASOLINE));
        assertFalse(ListingEquipmentPolicy.applies(VehicleFeature.WEIGHT_CARD_CURRENT,
                specs(BodyType.SEDAN, VehicleUsage.PRIVATE), Fuel.GASOLINE));

        DeclaredEquipment equipment = new DeclaredEquipment(
                List.of(VehicleFeature.SINGLE_OWNER, VehicleFeature.WEIGHT_CARD_CURRENT),
                null, null, null, specs(BodyType.SUV, VehicleUsage.PRIVATE));
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingEquipmentPolicy.check(equipment, Fuel.GASOLINE));
        assertEquals(ListingErrorCodes.LISTING_FEATURE_NOT_APPLICABLE, exception.getCode());
        assertEquals(List.of("WEIGHT_CARD_CURRENT"), exception.getDetails());
    }

    @Test
    void theOtherNewFeaturesShouldApplyToAnyVehicle() {
        for (VehicleFeature feature : List.of(VehicleFeature.REAR_DEFROSTER, VehicleFeature.HILL_DESCENT_CONTROL,
                VehicleFeature.TRIP_COMPUTER)) {
            assertTrue(ListingEquipmentPolicy.applies(feature, specs(BodyType.SEDAN, VehicleUsage.PRIVATE), Fuel.GASOLINE),
                    feature.name());
        }
    }

    private static TechnicalSpecs specs(BodyType bodyType, VehicleUsage usage) {
        return new TechnicalSpecs(bodyType, null, usage, null, null, null, null, null, null, null, null, null, null,
                null, null);
    }
}
