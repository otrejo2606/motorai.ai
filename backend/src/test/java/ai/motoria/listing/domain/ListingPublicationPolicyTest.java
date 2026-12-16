package ai.motoria.listing.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListingPublicationPolicyTest {

    private static final List<String> REQUIRED = List.of("FRONT", "DASHBOARD_ODOMETER", "VIN");

    @Test
    void completeListingShouldBePublishable() {
        ListingPublicationPolicy.Result result = ListingPublicationPolicy.evaluate(
                true, true, 2, REQUIRED, REQUIRED);

        assertTrue(result.publishable());
    }

    @Test
    void missingOdometerPhotoShouldBeReported() {
        ListingPublicationPolicy.Result result = ListingPublicationPolicy.evaluate(
                true, true, 2, REQUIRED, List.of("FRONT", "VIN"));

        assertEquals(List.of(ListingPublicationPolicy.PHOTOS_INCOMPLETE), result.violations());
        assertEquals(List.of("DASHBOARD_ODOMETER"), result.missingSlots());
    }

    @Test
    void missingVehicleDataAndLevelOneIdentityShouldBeReported() {
        ListingPublicationPolicy.Result result = ListingPublicationPolicy.evaluate(
                true, false, 1, REQUIRED, REQUIRED);

        assertEquals(List.of(ListingPublicationPolicy.VEHICLE_DATA_INCOMPLETE,
                ListingPublicationPolicy.IDENTITY_LEVEL_REQUIRED), result.violations());
    }

    @Test
    void theRegistryNeverBlocksThePublication() {
        // add-publicacion-pagada: an unverified vehicle or a seller who is not the owner only lowers the trust level.
        ListingPublicationPolicy.Result result = ListingPublicationPolicy.evaluate(
                true, true, 2, REQUIRED, REQUIRED);

        assertTrue(result.publishable());
    }

    @Test
    void photoToRepeatShouldBlockReview() {
        ListingPublicationPolicy.Result result = ListingPublicationPolicy.evaluate(
                true, true, 2, REQUIRED, REQUIRED, List.of("VIN"));

        assertEquals(List.of(ListingPublicationPolicy.PHOTOS_TO_REPEAT), result.violations());
        assertEquals(List.of("VIN"), result.slotsToRepeat());
        assertTrue(result.missingSlots().isEmpty());
    }

    @Test
    void noPhotoToRepeatShouldKeepThePreviousRules() {
        ListingPublicationPolicy.Result result = ListingPublicationPolicy.evaluate(
                true, true, 2, REQUIRED, REQUIRED, List.of());

        assertTrue(result.publishable());
        assertTrue(result.slotsToRepeat().isEmpty());
    }

    @Test
    void emptyTitleShouldBlockReview() {
        ListingPublicationPolicy.Result result = ListingPublicationPolicy.evaluate(
                false, true, 2, REQUIRED, REQUIRED);

        assertEquals(List.of(ListingPublicationPolicy.CONTENT_INCOMPLETE), result.violations());
    }

    @Test
    void registryFuelShouldMapToCatalog() {
        assertEquals(Fuel.GASOLINE, Fuel.fromRegistry("GASOLINA"));
        assertEquals(Fuel.DIESEL, Fuel.fromRegistry("Diesel"));
        assertEquals(Fuel.PLUG_IN_HYBRID, Fuel.fromRegistry("HIBRIDO ENCHUFABLE"));
        assertEquals(Fuel.ELECTRIC, Fuel.fromRegistry("ELECTRICO"));
        assertEquals(Fuel.OTHER, Fuel.fromRegistry("HIDROGENO"));
    }
}
