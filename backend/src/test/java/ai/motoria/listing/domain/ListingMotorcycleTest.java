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

/** add-motos-cuadraciclos: equipment, technical sheet and category rules of motorcycles and ATVs. */
class ListingMotorcycleTest {

    private static TechnicalSpecs specs(BodyType bodyType, Drivetrain drivetrain, Integer doors) {
        return new TechnicalSpecs(bodyType, drivetrain, null, null, null, null, null, doors, null, null, null, 150, 1,
                null, null);
    }

    private static DeclaredEquipment equipment(List<VehicleFeature> features, TechnicalSpecs specs) {
        return new DeclaredEquipment(features, null, null, null, specs);
    }

    @Test
    void familiesGroupTrucksAndVansWithCars() {
        assertEquals(ListingCategory.CAR, ListingCategory.TRUCK.family());
        assertEquals(ListingCategory.CAR, ListingCategory.VAN.family());
        assertEquals(ListingCategory.MOTORCYCLE, ListingCategory.MOTORCYCLE.family());
        assertEquals(ListingCategory.ATV, ListingCategory.ATV.family());
        assertEquals(ListingCategory.CAR, ListingCategory.orCar(null));
    }

    @Test
    void aMotorcycleAcceptsItsOwnEquipmentAndBody() {
        ListingEquipmentPolicy.check(equipment(
                List.of(VehicleFeature.ABS_BRAKES, VehicleFeature.TOP_CASE, VehicleFeature.ELECTRIC_START),
                specs(BodyType.NAKED, null, null)), Fuel.GASOLINE, ListingCategory.MOTORCYCLE);
    }

    @Test
    void carEquipmentDoesNotApplyToAMotorcycle() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> ListingEquipmentPolicy.check(
                equipment(List.of(VehicleFeature.AIR_CONDITIONING, VehicleFeature.FRONT_AIRBAGS),
                        specs(BodyType.SCOOTER, null, null)), Fuel.GASOLINE, ListingCategory.MOTORCYCLE));
        assertEquals("LISTING_FEATURE_NOT_APPLICABLE", error.getCode());
    }

    @Test
    void motorcycleEquipmentDoesNotApplyToACar() {
        assertThrows(InvalidRequestException.class, () -> ListingEquipmentPolicy.check(
                equipment(List.of(VehicleFeature.TOP_CASE), specs(BodyType.SEDAN, null, 4)),
                Fuel.GASOLINE, ListingCategory.CAR));
    }

    @Test
    void aMotorcycleHasNoDoorsDrivetrainNorCarBody() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> ListingEquipmentPolicy.check(
                equipment(List.of(), specs(BodyType.SEDAN, Drivetrain.FWD, 4)), Fuel.GASOLINE,
                ListingCategory.MOTORCYCLE));
        assertEquals("LISTING_SPEC_NOT_APPLICABLE", error.getCode());
        assertEquals(List.of("bodyType", "doors", "drivetrain"), error.getDetails());
    }

    @Test
    void anAtvKeepsItsDrivetrainAndWinch() {
        ListingEquipmentPolicy.check(equipment(List.of(VehicleFeature.WINCH, VehicleFeature.CARGO_RACKS),
                specs(BodyType.QUAD, Drivetrain.FOUR_WD, null)), Fuel.GASOLINE, ListingCategory.ATV);
        assertFalse(BodyType.QUAD.fits(ListingCategory.MOTORCYCLE));
        assertTrue(BodyType.OTHER.fits(ListingCategory.ATV));
    }

    @Test
    void changingToMotorcycleDropsWhatDoesNotApply() {
        Listing listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, null, null,
                BigDecimal.valueOf(2_500_000), "CRC", 12_000);
        listing.updateEquipment(equipment(List.of(VehicleFeature.ABS_BRAKES, VehicleFeature.AIR_CONDITIONING),
                specs(BodyType.SEDAN, Drivetrain.FWD, 4)));

        listing.changeCategory(ListingCategory.MOTORCYCLE);

        assertEquals(ListingCategory.MOTORCYCLE, listing.getCategory());
        assertEquals(List.of(VehicleFeature.ABS_BRAKES), listing.getFeatures());
        assertNull(listing.getTechnicalSpecs().bodyType());
        assertNull(listing.getTechnicalSpecs().drivetrain());
        assertNull(listing.getTechnicalSpecs().doors());
        assertEquals(150, listing.getTechnicalSpecs().engineDisplacementCc());
    }

    @Test
    void theCarSectionAlsoFindsTrucksAndVans() {
        assertEquals(List.of(ListingCategory.CAR, ListingCategory.TRUCK, ListingCategory.VAN),
                ListingSearchParserAccess.categories(List.of("CAR")));
        assertEquals(List.of(ListingCategory.MOTORCYCLE), ListingSearchParserAccess.categories(List.of("MOTORCYCLE")));
    }
}
