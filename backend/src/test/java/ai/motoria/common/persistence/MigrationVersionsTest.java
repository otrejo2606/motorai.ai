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
 * in V20 to V39, the columns of V11 that the listing entity maps, the notary tables of V12 (add-inscripcion-notarios) and
 * the search columns and indexes of V13 (add-busqueda-dinamica) and the appointment and transfer tables of V14
 * (add-citas-y-compraventa).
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
        assertTrue(unique.contains(12), "V12 (add-inscripcion-notarios) is missing");
        assertTrue(unique.contains(13), "V13 (add-busqueda-dinamica) is missing");
        assertTrue(unique.contains(14), "V14 (add-citas-y-compraventa) is missing");
    }

    @Test
    void v14ShouldCreateTheAppointmentTablesAndTheTransferRequestWithAuditAndChecks() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V14__citas_compraventa.sql"), StandardCharsets.UTF_8);
        assertTrue(sql.contains("CREATE SCHEMA IF NOT EXISTS appointment;"), "V14 must create its own schema");
        for (String table : List.of("appointment.safe_point", "appointment.availability_window",
                "appointment.availability_exception", "appointment.appointment", "notary.transfer_request")) {
            int start = sql.indexOf("CREATE TABLE " + table + " (");
            assertTrue(start >= 0, "V14 must create " + table);
            int end = sql.indexOf(");", start);
            String body = sql.substring(start, end);
            for (String column : List.of("created_at", "created_by", "updated_at", "updated_by")) {
                assertTrue(body.contains(column + " "), table + " needs the audit column " + column);
            }
        }
        for (String status : List.of("'REQUESTED'", "'CONFIRMED'", "'RESCHEDULE_PROPOSED'", "'CANCELLED_BY_BUYER'",
                "'CANCELLED_BY_SELLER'", "'CANCELLED_BY_MOTORIA'", "'COMPLETED'", "'NO_SHOW'")) {
            assertTrue(sql.contains(status), "the appointment status check must list " + status);
        }
        for (String status : List.of("'NOTARY_ASSIGNED'", "'DOCUMENTS_PENDING'", "'SCHEDULED'", "'SIGNED'",
                "'REGISTERED'", "'CANCELLED'")) {
            assertTrue(sql.contains(status), "the transfer status check must list " + status);
        }
        for (String constraint : List.of("appointment_status_ck", "appointment_proposal_ck",
                "transfer_request_status_ck", "transfer_request_cost_payer_ck", "transfer_request_buyer_consent_ck",
                "transfer_request_seller_consent_ck", "listing_transfer_cost_payer_ck",
                "listing_notarial_transfer_payer_ck")) {
            assertTrue(sql.contains(constraint), "V14 needs the check " + constraint);
        }
        for (String index : List.of("ux_appointment_vehicle_slot", "ux_appointment_vehicle_proposed_slot",
                "ux_appointment_listing_buyer_active", "ux_transfer_request_listing_open", "ux_safe_point_name")) {
            assertTrue(sql.contains("CREATE UNIQUE INDEX " + index + " "), "V14 must create the unique index " + index);
        }
        for (String index : List.of("ix_appointment_vehicle_starts ON appointment.appointment (vehicle_id, starts_at)",
                "ix_transfer_request_status ON notary.transfer_request (status, status_changed_at, id)",
                "ix_transfer_request_notary ON notary.transfer_request (notary_user_id, status_changed_at DESC)")) {
            assertTrue(sql.contains("CREATE INDEX " + index), "V14 needs the index of its real queries: " + index);
        }
        assertTrue(sql.chars().allMatch(character -> character < 128), "V14 must be plain ASCII like V1 to V13");
        for (String column : List.of("includes_notarial_transfer", "transfer_cost_payer")) {
            assertTrue(sql.contains("ADD COLUMN " + column + " "), "V14 must add " + column);
        }
        assertFalse(sql.contains("latitude") || sql.contains("longitude"), "safe points carry no coordinates");
        assertFalse(sql.contains("DROP "), "V14 must not drop anything");
        assertFalse(sql.contains("UPDATE "), "V14 must not rewrite rows");
        assertFalse(sql.contains("updated_by ="), "V14 must not rewrite the audit columns");
        assertFalse(sql.contains("vehicle.vehicle"), "V14 must not read the vehicle schema");
    }

    @Test
    void v13ShouldAddTheSearchColumnsAndIndexesWithAuditUntouched() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V13__listing_search.sql"), StandardCharsets.UTF_8);
        for (String column : List.of("accepts_trade_in", "vehicle_condition", "plate_last_digit")) {
            assertTrue(sql.contains("ADD COLUMN " + column + " "), "V13 must add " + column);
        }
        assertTrue(sql.contains("plate_last_digit  smallint"), "the plate digit must be a smallint");
        assertTrue(sql.contains("plate_last_digit BETWEEN 0 AND 9"), "the plate digit needs its 0 to 9 check");
        for (String condition : List.of("'EXCELLENT'", "'VERY_GOOD'", "'GOOD'", "'FAIR'", "'FOR_REPAIR'")) {
            assertTrue(sql.contains(condition), "the condition check must list " + condition);
        }
        assertTrue(sql.contains("USING gin (vehicle_features jsonb_path_ops)"), "V13 needs the GIN index of the features");
        for (String index : List.of("ix_listing_status_published_at", "ix_listing_published_relevance",
                "ix_listing_published_price",
                "ix_listing_published_year", "ix_listing_published_mileage", "ix_listing_published_brand_model",
                "ix_listing_published_province")) {
            assertTrue(sql.contains("CREATE INDEX " + index + " "), "V13 must create " + index);
        }
        assertFalse(sql.contains("DROP "), "V13 must not drop anything");
        assertFalse(sql.contains("UPDATE "), "V13 must not rewrite rows");
        assertFalse(sql.contains("updated_by ="), "V13 must not rewrite the audit columns");
        assertFalse(sql.contains("vehicle.vehicle"), "V13 must not read the vehicle schema");
    }

    @Test
    void v12ShouldCreateTheNotaryTablesWithAuditAndStatusChecks() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V12__notary.sql"), StandardCharsets.UTF_8);
        assertTrue(sql.contains("CREATE SCHEMA IF NOT EXISTS notary;"), "V12 must create its own schema");
        assertFalse(sql.contains("partner."), "V12 must not use the F2 partner schema");
        for (String table : List.of("notary.notary_application", "notary.notary_document", "notary.notary_status_change")) {
            int start = sql.indexOf("CREATE TABLE " + table + " (");
            assertTrue(start >= 0, "V12 must create " + table);
            int end = sql.indexOf(");", start);
            String body = sql.substring(start, end);
            for (String column : List.of("created_at", "created_by", "updated_at", "updated_by")) {
                assertTrue(body.contains(column + " "), table + " needs the audit column " + column);
            }
        }
        for (String status : List.of("'DRAFT'", "'PENDING'", "'CHANGES_REQUESTED'", "'ACTIVE'", "'REJECTED'", "'SUSPENDED'")) {
            assertTrue(sql.contains(status), "the status check must list " + status);
        }
        for (String column : List.of("policy_insurer", "policy_number", "policy_amount", "policy_currency",
                "policy_valid_from", "policy_valid_until", "policy_verified_by", "policy_verified_at",
                "data_consent_revoked_at", "data_consent_revoked_version", "data_consent_revoked_by",
                "terms_revoked_at", "terms_revoked_version", "terms_revoked_by")) {
            assertTrue(sql.contains(column + " "), "V12 must add " + column);
        }
        assertTrue(sql.contains("notary_application_status_ck"), "V12 needs the status check");
        assertTrue(sql.contains("notary_application_consent_revoked_ck"), "V12 needs the consent withdrawal check");
        assertTrue(sql.contains("ux_notary_application_bar_card"), "V12 needs the unique bar card index");
        assertTrue(sql.contains("ux_notary_application_dnn_code"), "V12 needs the unique DNN code index");
        assertFalse(sql.contains("id_number "), "the identity number must never be stored in clear");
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
