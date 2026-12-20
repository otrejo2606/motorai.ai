package ai.motoria.listing.domain;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The portal keeps its own copy of the closed catalogs in {@code frontend/packages/api/src/equipment.ts}
 * (add-caracteristicas-vehiculo, design D6): same codes, same order, same category and same numeric limits as the
 * backend enums and {@link ListingEquipmentPolicy}. This test reads that file from the repository (Maven runs it from
 * {@code backend/}) and fails when both sides drift apart. It is skipped only when the frontend is not checked out.
 */
class FrontendEquipmentCatalogSyncTest {

    private static final Pattern QUOTED_CODE = Pattern.compile("'([A-Z0-9_]+)'");
    private static final Pattern CODE_AND_CATEGORY = Pattern.compile("([A-Z0-9_]+): '([A-Z_]+)'");
    private static final Pattern LIMIT = Pattern.compile("([a-zA-Z]+): [{] min: ([0-9]+), max: ([0-9]+) [}]");

    private static String source;

    @BeforeAll
    static void readFrontendCatalog() throws IOException {
        Path file = Path.of("..", "frontend", "packages", "api", "src", "equipment.ts");
        Assumptions.assumeTrue(Files.exists(file), "frontend catalog not checked out");
        source = Files.readString(file, StandardCharsets.UTF_8);
    }

    @Test
    void featureCodesOrderAndCategoriesShouldMatch() {
        String block = block("export const VEHICLE_FEATURE_CATALOG = {", "} as const");
        Map<String, String> frontend = new LinkedHashMap<>();
        Matcher matcher = CODE_AND_CATEGORY.matcher(block);
        while (matcher.find()) {
            frontend.put(matcher.group(1), matcher.group(2));
        }
        Map<String, String> backend = new LinkedHashMap<>();
        for (VehicleFeature feature : VehicleFeature.values()) {
            backend.put(feature.name(), feature.getCategory().name());
        }
        assertEquals(new ArrayList<>(backend.keySet()), new ArrayList<>(frontend.keySet()));
        assertEquals(backend, frontend);
    }

    @Test
    void familyFeatureSetsShouldMatch() {
        // add-motos-cuadraciclos: which equipment each family of vehicle offers.
        assertEquals(names(VehicleFamilyFeatures.NOT_FOR_CARS), quotedCodes("export const NOT_FOR_CARS_FEATURES", "];"));
        assertEquals(names(VehicleFamilyFeatures.MOTORCYCLE_FEATURES), quotedCodes("export const MOTORCYCLE_FEATURES", "];"));
        assertEquals(names(VehicleFamilyFeatures.ATV_FEATURES), quotedCodes("export const ATV_FEATURES", "];"));
        // add-casas-rodantes
        assertEquals(names(VehicleFamilyFeatures.RV_FEATURES), quotedCodes("export const RV_FEATURES", "];"));
    }

    private static java.util.Set<String> names(java.util.Set<VehicleFeature> features) {
        java.util.Set<String> names = new java.util.TreeSet<>();
        features.forEach(feature -> names.add(feature.name()));
        return names;
    }

    private static java.util.Set<String> quotedCodes(String start, String end) {
        java.util.Set<String> codes = new java.util.TreeSet<>();
        Matcher matcher = QUOTED_CODE.matcher(block(start, end));
        while (matcher.find()) {
            codes.add(matcher.group(1));
        }
        return codes;
    }

    @Test
    void singleChoiceCatalogsShouldMatch() {
        assertCatalog("VEHICLE_FEATURE_CATEGORIES", VehicleFeatureCategory.values());
        assertCatalog("BODY_TYPES", BodyType.values());
        assertCatalog("DRIVETRAINS", Drivetrain.values());
        assertCatalog("VEHICLE_USAGES", VehicleUsage.values());
        assertCatalog("CARGO_BODY_TYPES", CargoBodyType.values());
        assertCatalog("CAB_TYPES", CabType.values());
        assertCatalog("EXTERIOR_COLORS", VehicleColor.values());
        assertCatalog("INTERIOR_COLORS", InteriorColor.values());
        assertCatalog("VEHICLE_ORIGINS", VehicleOrigin.values());
    }

    @Test
    void numericLimitsShouldMatch() {
        String block = block("export const EQUIPMENT_LIMITS = {", "} as const");
        Map<String, List<Integer>> frontend = new LinkedHashMap<>();
        Matcher matcher = LIMIT.matcher(block);
        while (matcher.find()) {
            frontend.put(matcher.group(1), List.of(Integer.valueOf(matcher.group(2)), Integer.valueOf(matcher.group(3))));
        }
        Map<String, List<Integer>> backend = new LinkedHashMap<>();
        backend.put("cargoCapacityKg", List.of(ListingEquipmentPolicy.CARGO_CAPACITY_MIN, ListingEquipmentPolicy.CARGO_CAPACITY_MAX));
        backend.put("axles", List.of(ListingEquipmentPolicy.AXLES_MIN, ListingEquipmentPolicy.AXLES_MAX));
        backend.put("doors", List.of(ListingEquipmentPolicy.DOORS_MIN, ListingEquipmentPolicy.DOORS_MAX));
        backend.put("seats", List.of(ListingEquipmentPolicy.SEATS_MIN, ListingEquipmentPolicy.SEATS_MAX));
        backend.put("engineDisplacementCc", List.of(ListingEquipmentPolicy.DISPLACEMENT_MIN, ListingEquipmentPolicy.DISPLACEMENT_MAX));
        backend.put("cylinders", List.of(ListingEquipmentPolicy.CYLINDERS_MIN, ListingEquipmentPolicy.CYLINDERS_MAX));
        backend.put("electricRangeKm", List.of(ListingEquipmentPolicy.ELECTRIC_RANGE_MIN, ListingEquipmentPolicy.ELECTRIC_RANGE_MAX));
        assertEquals(backend, frontend);
    }

    @Test
    void extraTextLimitShouldMatch() {
        assertTrue(source.contains("FEATURES_EXTRA_MAX_LENGTH = " + VehicleFeatureCatalog.EXTRA_MAX_LENGTH + ";"),
                "FEATURES_EXTRA_MAX_LENGTH differs from VehicleFeatureCatalog.EXTRA_MAX_LENGTH");
    }

    private static void assertCatalog(String name, Enum<?>[] values) {
        String block = block("export const " + name + " = [", "] as const");
        List<String> frontend = new ArrayList<>();
        Matcher matcher = QUOTED_CODE.matcher(block);
        while (matcher.find()) {
            frontend.add(matcher.group(1));
        }
        assertEquals(Arrays.stream(values).map(Enum::name).toList(), frontend, name);
    }

    private static String block(String start, String end) {
        int from = source.indexOf(start);
        assertTrue(from >= 0, "missing in equipment.ts: " + start);
        int to = source.indexOf(end, from + start.length());
        assertTrue(to > from, "unterminated in equipment.ts: " + start);
        return source.substring(from + start.length(), to);
    }
}
