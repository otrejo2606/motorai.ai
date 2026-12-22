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
 * Convention of the Flyway migrations (add-caracteristicas-vehiculo task 2.x): unique versions, F1 in V1 to V19, F2 in
 * V20 to V39 and F3 in V40 to V59, the columns of V11 that the listing entity maps, the notary tables of V12
 * (add-inscripcion-notarios) and the search columns and indexes of V13 (add-busqueda-dinamica), the appointment and
 * transfer tables of V14 (add-citas-y-compraventa), V20 to V25 of add-inspeccion-ia-certificacion and V40 of
 * add-comparador-precio.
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
        // F3 (add-comparador-precio) uses V40 to V59: F2 keeps V26 to V39 for its fixes, and Flyway applies in order, so
        // every F3 migration comes after every F2 one.
        // F5 (add-cobros-motoria and later F5 changes) uses V60 to V79; the changes of the master plan use V80 to V99
        // (V80 is the suspension of the seal, add-sello-trust-verified D7). V80 to V99 is full: the next changes use V100
        // to V199 (V100 is add-gama-alta-coleccion), always above the highest version already committed.
        assertTrue(versions.stream().allMatch(v -> v >= 1 && v <= 199),
                "migration version outside the reserved ranges (F1 V1 to V19, F2 V20 to V39, F3 V40 to V59, F5 V60 to V79,"
                        + " master plan V80 to V199): "
                        + versions);
        assertTrue(unique.contains(11), "V11 (add-caracteristicas-vehiculo) is missing");
        assertTrue(unique.contains(12), "V12 (add-inscripcion-notarios) is missing");
        assertTrue(unique.contains(13), "V13 (add-busqueda-dinamica) is missing");
        assertTrue(unique.contains(14), "V14 (add-citas-y-compraventa) is missing");
        for (int version = 20; version <= 25; version++) {
            assertTrue(unique.contains(version), "V" + version + " (add-inspeccion-ia-certificacion) is missing");
        }
        assertTrue(unique.contains(40), "V40 (add-comparador-precio) is missing");
        assertTrue(unique.contains(60), "V60 (add-cobros-motoria) is missing");
    }

    @Test
    void v40ShouldCreateThePricingTablesInTheAiSchemaWithAuditChecksAndIndexes() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V40__comparador_precio.sql"), StandardCharsets.UTF_8);
        assertTrue(sql.chars().allMatch(character -> character < 128), "V40 must be plain ASCII");
        for (String table : List.of("ai.reference_price", "ai.running_cost")) {
            int start = sql.indexOf("CREATE TABLE " + table + " (");
            assertTrue(start >= 0, "V40 must create " + table);
            String body = sql.substring(start, sql.indexOf(");", start));
            for (String column : List.of("created_at", "created_by", "updated_at", "updated_by")) {
                assertTrue(body.contains(column + " "), table + " needs the audit column " + column);
            }
        }
        for (String constraint : List.of("reference_price_model_year_ck", "reference_price_price_ck",
                "reference_price_currency_ck", "reference_price_mileage_ck", "reference_price_validity_ck",
                "reference_price_deactivation_ck", "running_cost_years_ck", "running_cost_data_ck",
                "running_cost_km_per_liter_ck", "running_cost_maintenance_ck", "running_cost_deactivation_ck")) {
            assertTrue(sql.contains("CONSTRAINT " + constraint + " CHECK"), "V40 needs the check " + constraint);
        }
        assertTrue(sql.contains("CREATE INDEX ix_reference_price_lookup"), "V40 needs the reference price lookup index");
        assertTrue(sql.contains("CREATE INDEX ix_running_cost_lookup"), "V40 needs the running cost lookup index");
        assertTrue(sql.contains("ON listing.listing (lower(brand), lower(model), model_year)")
                && sql.contains("WHERE status = 'SOLD';"), "V40 needs the index of the sold comparables");
        assertFalse(sql.contains("UPDATE "), "V40 must not rewrite rows");
        assertFalse(sql.contains("DROP "), "V40 must not drop anything");
        assertFalse(sql.contains("CREATE SCHEMA"), "V40 uses the ai schema of V5");
        assertFalse(sql.contains("REFERENCES "), "no FK between schemas");
    }

    @Test
    void v70ShouldCompleteTheCatalogOfCostaRicaWithIsoCountriesWithoutDroppingAnything() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V70__catalogo_mercado_cr.sql"), StandardCharsets.UTF_8);
        assertTrue(sql.chars().allMatch(character -> character < 128), "V70 must be plain ASCII");
        assertFalse(sql.contains("DROP "), "V70 must not drop anything");
        assertFalse(sql.contains("DELETE "), "V70 must not delete rows");
        assertTrue(sql.contains("ALTER TABLE catalog.wmi ADD COLUMN country_code varchar(2);"), "ISO 3780 country");
        assertTrue(sql.contains("CONSTRAINT wmi_country_ck CHECK"), "the ISO 3166-1 alpha-2 format is checked");
        assertTrue(sql.contains("WHERE m.code = v.make_code AND m.manufacturer_code IS NULL"),
                "only the makes without manufacturer get one");
        assertTrue(sql.contains("WHERE catalog.pending.status = 'PENDING'"), "a decision of an ADMIN is kept");
        assertEquals(4, Pattern.compile("ON CONFLICT [(]").matcher(sql).results().count(), "every insert is idempotent");
    }

    @Test
    void v41ShouldCreateTheCatalogSchemaWithAuditChecksAndOnlyInternalForeignKeys() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V41__catalogo_vehiculos.sql"), StandardCharsets.UTF_8);
        assertTrue(sql.chars().allMatch(character -> character < 128), "V41 must be plain ASCII");
        assertTrue(sql.contains("CREATE SCHEMA IF NOT EXISTS catalog;"), "V41 creates the catalog schema");
        for (String table : List.of("catalog.manufacturer", "catalog.wmi", "catalog.make", "catalog.model",
                "catalog.version", "catalog.sync_run", "catalog.pending", "catalog.pending_listing")) {
            int start = sql.indexOf("CREATE TABLE " + table + " (");
            assertTrue(start >= 0, "V41 must create " + table);
            String body = sql.substring(start, sql.indexOf(");", start));
            for (String column : List.of("created_at", "created_by", "updated_at", "updated_by")) {
                assertTrue(Pattern.compile(column + " +(timestamptz|varchar[(]255[)]) +NOT NULL").matcher(body).find(),
                        table + " needs the NOT NULL audit column " + column);
            }
        }
        for (String constraint : List.of("make_code_ck", "model_code_ck", "version_code_ck", "version_years_ck",
                "wmi_format_ck", "pending_level_ck", "pending_status_ck", "pending_origin_ck", "pending_resolved_ck",
                "pending_decision_ck", "make_source_ck")) {
            assertTrue(sql.contains("CONSTRAINT " + constraint + " CHECK"), "V41 needs the check " + constraint);
        }
        assertTrue(sql.contains("'PENDING', 'APPROVED', 'MAPPED', 'REJECTED'"), "the statuses of the inbox");
        assertTrue(sql.contains("'NHTSA_VPIC', 'MOTORIA'"), "the sources of the catalog");
        Matcher references = Pattern.compile("REFERENCES ([a-z_]+)[.]").matcher(sql);
        while (references.find()) {
            assertEquals("catalog", references.group(1), "foreign keys only inside the catalog schema");
        }
        for (String column : List.of("catalog_make_code", "catalog_model_code", "catalog_version_code")) {
            assertTrue(sql.contains("ADD COLUMN " + column), "listing.listing needs " + column);
        }
        for (String index : List.of("ix_listing_published_catalog_make", "ix_listing_published_catalog_model",
                "ix_listing_published_catalog_version", "ix_listing_sold_catalog_model", "ix_listing_catalog_unmatched",
                "ix_reference_price_catalog", "ux_catalog_pending_level_code", "ux_catalog_pending_listing")) {
            assertTrue(sql.contains(" " + index + " ON "), "V41 needs the index " + index);
        }
        assertFalse(sql.contains("UPDATE "), "V41 must not rewrite rows");
        assertFalse(sql.contains("DELETE "), "V41 must not delete rows");
        assertFalse(sql.contains("DROP "), "V41 must not drop anything");
        assertFalse(sql.contains("ROW LEVEL SECURITY"), "no RLS in this repository");
        assertFalse(sql.contains("GRANT "), "no GRANT in this repository");
    }

    @Test
    void v42ShouldOnlyInsertTheSeedOfOmniaAsSystem() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V42__catalogo_vehiculos_carga.sql"), StandardCharsets.UTF_8);
        assertTrue(sql.chars().allMatch(character -> character < 128), "V42 must be plain ASCII");
        for (String table : List.of("catalog.manufacturer", "catalog.wmi", "catalog.make", "catalog.model")) {
            assertTrue(sql.contains("INSERT INTO " + table + " ("), "V42 loads " + table);
        }
        assertEquals(4, sql.split("INSERT INTO ", -1).length - 1, "one INSERT per table");
        assertEquals(4, sql.split("DO NOTHING;", -1).length - 1, "every INSERT is idempotent");
        assertTrue(sql.contains("'system'"), "the seed is audited as system");
        assertTrue(sql.contains("'NHTSA_VPIC'"), "the seed comes from vPIC, the source of OMNIA");
        assertFalse(sql.contains("UPDATE "), "V42 must not rewrite rows");
        assertFalse(sql.contains("DELETE "), "V42 must not delete rows");
        assertFalse(sql.contains("DROP "), "V42 must not drop anything");
        assertFalse(sql.contains("CREATE "), "V42 only loads data");
    }

    @Test
    void inspectionMigrationsShouldBeAsciiAndCreateTheirTablesWithAudit() throws IOException {
        List<String> files = List.of("V20__media_huella.sql", "V21__vehicle_diferencia_fuente.sql", "V22__partner.sql",
                "V23__inspection.sql", "V24__certification.sql", "V25__listing_certificacion.sql");
        for (String file : files) {
            byte[] content = Files.readAllBytes(MIGRATIONS.resolve(file));
            for (byte value : content) {
                assertTrue(value >= 0, file + " must be pure ASCII");
            }
        }
        for (String table : List.of("partner.partner", "partner.partner_operator", "partner.appointment",
                "inspection.inspection", "inspection.inspection_photo", "inspection.damage_finding",
                "inspection.inspection_alert", "inspection.odometer_reading", "inspection.checklist_item",
                "inspection.checklist_result", "inspection.obd_code", "certification.certification")) {
            String schema = table.substring(0, table.indexOf('.'));
            String file = switch (schema) {
                case "partner" -> "V22__partner.sql";
                case "inspection" -> "V23__inspection.sql";
                default -> "V24__certification.sql";
            };
            String sql = Files.readString(MIGRATIONS.resolve(file), StandardCharsets.UTF_8);
            int start = sql.indexOf("CREATE TABLE " + table + " (");
            assertTrue(start >= 0, file + " must create " + table);
            String body = sql.substring(start, sql.indexOf(");", start));
            for (String column : List.of("created_at", "created_by", "updated_at", "updated_by")) {
                assertTrue(body.contains(column + " "), table + " needs the audit column " + column);
            }
        }
    }

    @Test
    void v22ShouldKeepTheInspectionAppointmentApartFromTheBuyerSellerAppointment() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V22__partner.sql"), StandardCharsets.UTF_8);
        assertFalse(sql.contains("appointment.appointment"), "V22 must not touch the appointment schema of V14");
        assertFalse(sql.contains("CONSTRAINT appointment_"), "partner.appointment constraints are prefixed partner_");
        assertTrue(sql.contains("ux_partner_appointment_active_inspection"), "V22 needs one active appointment per inspection");
    }

    @Test
    void v25ShouldAddTheCertificationAndReplaceTheRelevanceIndex() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V25__listing_certificacion.sql"), StandardCharsets.UTF_8);
        for (String column : List.of("certification_id", "inspection_id", "certification_level", "certification_rank",
                "certified_until")) {
            assertTrue(sql.contains("ADD COLUMN IF NOT EXISTS " + column + " "), "V25 must add " + column);
        }
        assertTrue(sql.contains("certification_rank  integer NOT NULL DEFAULT 0"), "existing listings get rank 0");
        assertTrue(sql.contains("DROP INDEX IF EXISTS listing.ix_listing_published_relevance;"),
                "V25 must replace the relevance index of V13");
        assertTrue(sql.contains("(certification_rank DESC, trust_level DESC, published_at DESC NULLS LAST, id)"),
                "the relevance index must follow ListingSearchSql.orderBy(RELEVANCE)");
        assertTrue(sql.contains("ix_listing_published_certification"), "V25 needs the certification filter index");
        assertFalse(sql.contains("certification_rank > 0"),
                "the certification index predicate must not depend on the rank, which the search binds as a parameter");
        assertFalse(sql.contains("UPDATE "), "V25 must not rewrite rows");
    }

    @Test
    void v21ShouldAddTheDiscrepancySourceWithoutRewritingRows() throws IOException {
        String sql = Files.readString(MIGRATIONS.resolve("V21__vehicle_diferencia_fuente.sql"), StandardCharsets.UTF_8);
        assertTrue(sql.contains("source        varchar(30) NOT NULL DEFAULT 'SELLER_DECLARED'"),
                "existing discrepancies get SELLER_DECLARED through the column default");
        assertTrue(sql.contains("ALTER COLUMN source DROP DEFAULT"), "new rows must set their source");
        assertTrue(sql.contains("CHECK (source IN ('SELLER_DECLARED', 'PHOTO_OBSERVED'))"),
                "the check must match DiscrepancySource");
        assertFalse(sql.contains("UPDATE "), "V21 must not rewrite rows");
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
