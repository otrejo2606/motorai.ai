package ai.motoria.listing.domain;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.exception.ListingErrorCodes;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VehicleFeatureCatalogTest {

    @Test
    void resolveShouldReturnTheFeaturesInCatalogOrder() {
        List<VehicleFeature> features = VehicleFeatureCatalog.resolve(List.of("ALARM", " RADIO ", "AIR_CONDITIONING"));

        assertEquals(List.of(VehicleFeature.AIR_CONDITIONING, VehicleFeature.RADIO, VehicleFeature.ALARM), features);
    }

    @Test
    void resolveShouldAcceptAnEmptyOrMissingList() {
        assertEquals(List.of(), VehicleFeatureCatalog.resolve(List.of()));
        assertEquals(List.of(), VehicleFeatureCatalog.resolve(null));
    }

    @Test
    void resolveShouldRejectUnknownCodesWithTheCodesAsDetails() {
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> VehicleFeatureCatalog.resolve(List.of("RADIO", "WARP_DRIVE", "radio")));

        assertEquals(ListingErrorCodes.LISTING_FEATURE_UNKNOWN, exception.getCode());
        assertEquals(400, exception.getStatus());
        assertEquals(List.of("WARP_DRIVE", "radio"), exception.getDetails());
    }

    @Test
    void resolveShouldRejectTheFormerDrivetrainToggles() {
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> VehicleFeatureCatalog.resolve(List.of("FOUR_WHEEL_DRIVE", "ALL_WHEEL_DRIVE", "LOW_RANGE")));

        assertEquals(ListingErrorCodes.LISTING_FEATURE_UNKNOWN, exception.getCode());
    }

    @Test
    void resolveShouldRejectRepeatedCodes() {
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> VehicleFeatureCatalog.resolve(List.of("RADIO", "ALARM", "RADIO")));

        assertEquals(ListingErrorCodes.LISTING_FEATURE_DUPLICATED, exception.getCode());
        assertEquals(List.of("RADIO"), exception.getDetails());
    }

    @Test
    void fromStoredShouldIgnoreCodesThatAreNoLongerInTheCatalog() {
        assertEquals(List.of(VehicleFeature.RADIO, VehicleFeature.ALARM),
                VehicleFeatureCatalog.fromStored(List.of("ALARM", "REMOVED_CODE", "RADIO", "ALARM")));
        assertEquals(List.of(), VehicleFeatureCatalog.fromStored(null));
    }

    @Test
    void checkExtraShouldTrimAndLimitTheText() {
        assertNull(VehicleFeatureCatalog.checkExtra(null));
        assertNull(VehicleFeatureCatalog.checkExtra("   "));
        assertEquals("Winch", VehicleFeatureCatalog.checkExtra("  Winch  "));
        assertEquals(500, VehicleFeatureCatalog.checkExtra("x".repeat(500)).length());

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> VehicleFeatureCatalog.checkExtra("x".repeat(501)));
        assertEquals(ListingErrorCodes.LISTING_FEATURES_EXTRA_TOO_LONG, exception.getCode());
    }

    @Test
    void everyFeatureShouldHaveACategoryAndEveryCategoryShouldHaveFeatures() {
        Set<VehicleFeatureCategory> used = EnumSet.noneOf(VehicleFeatureCategory.class);
        for (VehicleFeature feature : VehicleFeature.values()) {
            assertNotNull(feature.getCategory(), feature.name());
            used.add(feature.getCategory());
        }
        assertEquals(EnumSet.allOf(VehicleFeatureCategory.class), used);
    }

    @Test
    void featuresOfTheSameCategoryShouldBeContiguous() {
        // The portal groups by category in catalog order: a category must not reappear after another one started.
        List<VehicleFeatureCategory> order = Arrays.stream(VehicleFeature.values())
                .map(VehicleFeature::getCategory)
                .distinct()
                .toList();
        assertEquals(Arrays.asList(VehicleFeatureCategory.values()), order);
        long changes = 0;
        VehicleFeatureCategory previous = null;
        for (VehicleFeature feature : VehicleFeature.values()) {
            if (feature.getCategory() != previous) {
                changes++;
                previous = feature.getCategory();
            }
        }
        assertEquals(VehicleFeatureCategory.values().length, changes);
    }

    @Test
    void accessoriesShouldGroupTheInstalledExtrasBeforeTheHistory() {
        for (VehicleFeature feature : List.of(VehicleFeature.SNORKEL, VehicleFeature.WINCH, VehicleFeature.AMPLIFIER,
                VehicleFeature.SUBWOOFER, VehicleFeature.SIDE_STEPS, VehicleFeature.TOW_HITCH, VehicleFeature.BEDLINER,
                VehicleFeature.BED_COVER)) {
            assertEquals(VehicleFeatureCategory.ACCESSORIES, feature.getCategory(), feature.name());
        }
        List<VehicleFeatureCategory> categories = Arrays.asList(VehicleFeatureCategory.values());
        assertEquals(categories.indexOf(VehicleFeatureCategory.HISTORY) - 1,
                categories.indexOf(VehicleFeatureCategory.ACCESSORIES));
    }

    @Test
    void theCatalogShouldNotOfferTheNoAccidentsClaim() {
        Set<String> codes = Arrays.stream(VehicleFeature.values()).map(Enum::name).collect(Collectors.toSet());
        assertTrue(codes.stream().noneMatch(code -> code.contains("ACCIDENT") || code.contains("CRASH")));
    }

    @Test
    void theCatalogShouldHaveTheFeaturesAddedForTheSearch() {
        // add-busqueda-dinamica: 125 + 4 codes; add-motos-cuadraciclos: + 20 motorcycle and ATV codes;
        // add-casas-rodantes: + 11 RV living area codes.
        assertEquals(160, VehicleFeature.values().length);
        assertEquals(VehicleFeatureCategory.COMFORT, VehicleFeature.REAR_DEFROSTER.getCategory());
        assertEquals(VehicleFeatureCategory.TECHNOLOGY, VehicleFeature.TRIP_COMPUTER.getCategory());
        assertEquals(VehicleFeatureCategory.SAFETY, VehicleFeature.HILL_DESCENT_CONTROL.getCategory());
        assertEquals(VehicleFeatureCategory.HISTORY, VehicleFeature.WEIGHT_CARD_CURRENT.getCategory());
    }
}
