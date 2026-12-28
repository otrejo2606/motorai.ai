package ai.motoria.listing.domain;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.service.ListingSearchParserAccess;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-casas-rodantes: equipment, technical sheet and category rules of RVs (motorhomes, camper vans, caravans). */
class ListingRvTest {

    private static TechnicalSpecs specs(BodyType bodyType, Drivetrain drivetrain, Integer doors, Integer seats) {
        return new TechnicalSpecs(bodyType, drivetrain, null, null, null, null, null, doors, seats, null, null, 2800, 4,
                null, null);
    }

    private static DeclaredEquipment equipment(List<VehicleFeature> features, TechnicalSpecs specs) {
        return new DeclaredEquipment(features, null, null, null, specs);
    }

    @Test
    void anRvIsItsOwnFamily() {
        assertEquals(ListingCategory.RV, ListingCategory.RV.family());
        assertFalse(ListingCategory.RV.isCarFamily());
        assertEquals(ListingCategory.RV, BodyType.MOTORHOME.family());
        assertEquals(ListingCategory.RV, BodyType.CAMPER_VAN.family());
        assertEquals(ListingCategory.RV, BodyType.CARAVAN.family());
        assertTrue(BodyType.OTHER.fits(ListingCategory.RV));
        assertFalse(BodyType.MOTORHOME.fits(ListingCategory.CAR));
        assertFalse(BodyType.VAN.fits(ListingCategory.RV));
    }

    @Test
    void aMotorhomeAcceptsTheLivingAreaDrivetrainAndSeats() {
        ListingEquipmentPolicy.check(equipment(
                List.of(VehicleFeature.AIR_CONDITIONING, VehicleFeature.KITCHENETTE, VehicleFeature.RV_BATHROOM,
                        VehicleFeature.SOLAR_PANELS, VehicleFeature.SIDE_AWNING, VehicleFeature.BIKE_RACK),
                specs(BodyType.MOTORHOME, Drivetrain.RWD, null, 6)), Fuel.DIESEL, ListingCategory.RV);
    }

    @Test
    void theLivingAreaDoesNotApplyToCarsMotorcyclesNorAtvs() {
        for (ListingCategory category : List.of(ListingCategory.CAR, ListingCategory.TRUCK, ListingCategory.MOTORCYCLE,
                ListingCategory.ATV)) {
            assertFalse(VehicleFamilyFeatures.applies(VehicleFeature.KITCHENETTE, category), category.name());
        }
        for (VehicleFeature feature : VehicleFeature.values()) {
            if (feature.getCategory() == VehicleFeatureCategory.LIVING) {
                assertTrue(VehicleFamilyFeatures.NOT_FOR_CARS.contains(feature), feature.name());
                assertTrue(VehicleFamilyFeatures.RV_FEATURES.contains(feature), feature.name());
            }
        }
    }

    @Test
    void carOnlyEquipmentDoesNotApplyToAnRv() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> ListingEquipmentPolicy.check(
                equipment(List.of(VehicleFeature.PANORAMIC_ROOF, VehicleFeature.TOP_CASE),
                        specs(BodyType.CAMPER_VAN, null, null, null)), Fuel.GASOLINE, ListingCategory.RV));
        assertEquals("LISTING_FEATURE_NOT_APPLICABLE", error.getCode());
        assertEquals(List.of("PANORAMIC_ROOF", "TOP_CASE"), error.getDetails());
    }

    @Test
    void anRvHasNoDoorsNorCarBody() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> ListingEquipmentPolicy.check(
                equipment(List.of(), specs(BodyType.MINIVAN, Drivetrain.FWD, 4, 7)), Fuel.GASOLINE,
                ListingCategory.RV));
        assertEquals("LISTING_SPEC_NOT_APPLICABLE", error.getCode());
        assertEquals(List.of("bodyType", "doors"), error.getDetails());
    }

    @Test
    void changingToRvKeepsTheDrivetrainAndSeats() {
        Listing listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, null, null,
                BigDecimal.valueOf(25_000_000), "CRC", 80_000);
        listing.updateEquipment(equipment(List.of(VehicleFeature.ABS_BRAKES, VehicleFeature.PANORAMIC_ROOF),
                specs(BodyType.VAN, Drivetrain.RWD, 4, 5)));

        listing.changeCategory(ListingCategory.RV);

        assertEquals(ListingCategory.RV, listing.getCategory());
        assertEquals(List.of(VehicleFeature.ABS_BRAKES), listing.getFeatures());
        assertNull(listing.getTechnicalSpecs().bodyType());
        assertNull(listing.getTechnicalSpecs().doors());
        assertEquals(Drivetrain.RWD, listing.getTechnicalSpecs().drivetrain());
        assertEquals(5, listing.getTechnicalSpecs().seats());
    }

    @Test
    void theRvSectionOnlyFindsRvs() {
        assertEquals(List.of(ListingCategory.RV), ListingSearchParserAccess.categories(List.of("RV")));
        assertEquals(List.of(ListingCategory.CAR, ListingCategory.TRUCK, ListingCategory.VAN),
                ListingSearchParserAccess.categories(List.of("CAR")));
    }

    @Test
    void aTowedCaravanCanBeListedWithoutMileage() {
        Listing listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.RV, null, null,
                BigDecimal.valueOf(9_000_000), "CRC", 0);
        assertEquals(0, listing.getMileage());
    }
}
