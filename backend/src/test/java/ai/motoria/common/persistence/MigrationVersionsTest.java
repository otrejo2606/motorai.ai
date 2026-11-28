package ai.motoria.common.persistence;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Convention of the Flyway migrations (add-caracteristicas-vehiculo task 2.x): unique versions, F1 in V1 to V19 and F2
 * in V20 to V39, and the columns of V11 that the listing entity maps.
 */
class MigrationVersionsTest {

    private static final Path MIGRATIONS = Path.of("src", "main", "resources", "db", "migration");
    private static final Pattern FILE_NAME = Pattern.compile("V([0-9]+)__[a-z0-9_]+[.]sql");

    @Test
    void versionsShouldBeUniqueAndFollowTheNamingConvention() throws IOException {
        List<Integer> versions = new ArrayList<>();
        try (Stream<Path> files = Files.list(MIGRATIONS)) {
            for (Path file : files.toList()) {
                String name = file.getFileName().toString();
                Matcher matcher = FILE_NAME.matcher(name);
                assertTrue(matcher.matches(), "migration file name: " + name);
                versions.add(Integer.valueOf(matcher.group(1)));
            }
        }
        Set<Integer> unique = new HashSet<>(versions);
        assertEquals(versions.size(), unique.size(), "repeated migration version");
        assertTrue(versions.stream().allMatch(v -> v >= 1 && v <= 39),
                "migration version outside the reserved ranges (F1 V1 to V19, F2 V20 to V39): " + versions);
        assertTrue(unique.contains(11), "V11 (add-caracteristicas-vehiculo) is missing");
    }

    @Test
    void v11ShouldAddTheEquipmentColumnsWithAuditUntouched() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V11__listing_vehicle_features.sql"), StandardCharsets.UTF_8);
        for (String column : List.of("vehicle_features", "features_extra", "tax_paid", "inspection_current", "body_type",
                "drivetrain", "vehicle_usage", "cargo_body_type", "cargo_capacity_kg", "axles", "cab_type", "doors",
                "seats", "exterior_color", "interior_color", "engine_displacement_cc", "cylinders", "vehicle_origin",
                "electric_range_km")) {
            assertTrue(sql.contains("ADD COLUMN " + column + " "), "V11 must add " + column);
        }
        assertTrue(sql.contains("ALTER COLUMN declared_equipment SET DEFAULT"), "declared_equipment needs a default");
        assertFalse(sql.contains("DROP COLUMN"), "V11 must not drop columns");
        assertFalse(sql.contains("updated_by ="), "V11 must not rewrite the audit columns");
    }
}
