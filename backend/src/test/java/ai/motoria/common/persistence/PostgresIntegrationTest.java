package ai.motoria.common.persistence;

import ai.motoria.common.port.MarketQuery;
import ai.motoria.listing.domain.ListingFacetGroup;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.ListingSort;
import ai.motoria.listing.dto.ListingSearchRequest;
import ai.motoria.listing.repository.ListingMarketSql;
import ai.motoria.listing.repository.ListingSearchSql;
import ai.motoria.listing.service.ListingSearchParser;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration against a real PostgreSQL (16 or newer): the real Flyway applies every migration, every CHECK and named
 * index of the migrations exists afterwards, the seed of the catalog is loaded and the native SQL of the search, its
 * facets and the comparables of the fair price runs against the real schema.
 *
 * <p>Tagged {@code postgres}: left out of the normal {@code mvn test} and run with
 * {@code backend/scripts/it-postgres.sh} (profile {@code it-postgres}), with the tests of {@code ai.motoria.postgres}.
 *
 * <p>Runs only when {@code MOTORIA_IT_DB_URL} points to an EMPTY database used only for this test (for example a
 * service container of the CI: {@code jdbc:postgresql://localhost:5432/motoria_it}); user and password come from
 * {@code MOTORIA_IT_DB_USER} and {@code MOTORIA_IT_DB_PASSWORD}. It never cleans nor drops anything, and refuses a
 * database whose name does not end in {@code _it}.
 */
@EnabledIfEnvironmentVariable(named = "MOTORIA_IT_DB_URL", matches = ".+")
@Tag("postgres")
class PostgresIntegrationTest {

    private static final Path MIGRATIONS = Path.of("src/main/resources/db/migration");
    private static final Pattern CHECK = Pattern.compile("CONSTRAINT ([a-z0-9_]+) CHECK");
    private static final Pattern INDEX = Pattern.compile("CREATE (?:UNIQUE )?INDEX (?:IF NOT EXISTS )?([a-z0-9_]+) ON");
    /** Group 1: an index created; group 2: an index dropped. */
    private static final Pattern INDEX_CHANGE = Pattern.compile(INDEX.pattern()
            + "|DROP INDEX (?:CONCURRENTLY )?(?:IF EXISTS )?(?:[a-z0-9_]+[.])?([a-z0-9_]+)");
    private static final Pattern PARAMETER = Pattern.compile("(?<!:):([a-zA-Z][a-zA-Z0-9_]*)");

    private static String url;
    private static String user;
    private static String password;

    @BeforeAll
    static void migrate() {
        url = System.getenv("MOTORIA_IT_DB_URL");
        user = System.getenv().getOrDefault("MOTORIA_IT_DB_USER", "postgres");
        password = System.getenv().getOrDefault("MOTORIA_IT_DB_PASSWORD", "");
        String database = url.replaceAll("[?].*$", "").replaceAll("^.*/", "");
        assertTrue(database.endsWith("_it"), "MOTORIA_IT_DB_URL must name a database ending in _it, not " + database);
        Flyway.configure().dataSource(url, user, password)
                .locations("classpath:db/migration", "classpath:db/reference")
                .baselineOnMigrate(true).baselineVersion("1").load().migrate();
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    @Test
    void flywayAppliesEveryMigrationUpToTheLatest() throws IOException {
        MigrationInfo[] applied = Flyway.configure().dataSource(url, user, password)
                .locations("classpath:db/migration", "classpath:db/reference").load().info().applied();
        for (MigrationInfo info : applied) {
            assertTrue(info.getState() == MigrationState.SUCCESS || info.getState() == MigrationState.BASELINE,
                    info.getVersion() + " is " + info.getState());
        }
        try (Stream<Path> files = Files.list(MIGRATIONS)) {
            int latest = files.map(file -> file.getFileName().toString())
                    .map(name -> Integer.parseInt(name.substring(1, name.indexOf("__")))).max(Integer::compare)
                    .orElseThrow();
            // The repeatable migrations of db/reference (reference data, add-costo-de-uso) have no version and are
            // applied after the versioned ones.
            List<MigrationInfo> versioned = java.util.Arrays.stream(applied)
                    .filter(info -> info.getVersion() != null).toList();
            assertEquals(String.valueOf(latest), versioned.get(versioned.size() - 1).getVersion().getVersion());
            assertTrue(java.util.Arrays.stream(applied).anyMatch(info -> info.getVersion() == null
                    && info.getScript().endsWith("R__consumo_referencia_epa.sql")), "the reference consumption loads");
        }
    }

    @Test
    void everyCheckAndNamedIndexOfTheMigrationsExists() throws IOException, SQLException {
        Set<String> checks = new TreeSet<>();
        Set<String> indexes = new TreeSet<>();
        try (Stream<Path> files = Files.list(MIGRATIONS)) {
            // In version order: an index that a later migration drops on purpose (V104 drops reservation_holding_uq
            // of V100) is not expected, unless a later one creates it again.
            List<Path> ordered = files.sorted(java.util.Comparator.comparingInt(PostgresIntegrationTest::version))
                    .toList();
            for (Path file : ordered) {
                String sql = Files.readString(file, StandardCharsets.UTF_8).replaceAll("--[^\n]*", "");
                collect(CHECK, sql, checks);
                Matcher matcher = INDEX_CHANGE.matcher(sql);
                while (matcher.find()) {
                    if (matcher.group(1) != null) {
                        indexes.add(matcher.group(1));
                    } else {
                        indexes.remove(matcher.group(2));
                    }
                }
            }
        }
        Set<String> dbChecks = names("SELECT conname FROM pg_constraint WHERE contype = 'c'");
        Set<String> dbIndexes = names("SELECT indexname FROM pg_indexes");
        Set<String> missingChecks = new TreeSet<>(checks);
        missingChecks.removeAll(dbChecks);
        Set<String> missingIndexes = new TreeSet<>(indexes);
        missingIndexes.removeAll(dbIndexes);
        // A later migration may replace a check or an index on purpose; those are listed here when it happens.
        assertTrue(missingChecks.isEmpty(), "checks declared but not in the database: " + missingChecks);
        assertTrue(missingIndexes.isEmpty(), "indexes declared but not in the database: " + missingIndexes);
    }

    @Test
    void theCatalogSeedIsLoadedAndItsCodesAreChecked() throws SQLException {
        try (Connection connection = connect()) {
            // V42 (vPIC): 76 manufacturers, 801 WMI, 138 makes, 4845 models; V70 (Costa Rica): 41 manufacturers, 36 makes
            // and 349 models more.
            assertEquals(117, count(connection, "catalog.manufacturer"));
            assertEquals(801, count(connection, "catalog.wmi"));
            assertEquals(174, count(connection, "catalog.make"));
            assertEquals(5194, count(connection, "catalog.model"), "4847 vPIC names (two normalize to one code) + 349");
            assertEquals(0, count(connection, "catalog.version"));
            assertEquals(0, scalar(connection, "SELECT count(*) FROM catalog.make WHERE manufacturer_code IS NULL"),
                    "every make has its manufacturer and so its ISO 3166-1 country");
            assertEquals(0, scalar(connection, "SELECT count(*) FROM catalog.manufacturer WHERE country_code IS NULL"));
            assertEquals(5, scalar(connection, "SELECT count(*) FROM catalog.wmi WHERE country_code IS NULL"),
                    "only the WMI ranges without a certain ISO 3780 country stay without one");
            assertEquals(List.of("DE", "JP", "IT", "MX", "FR"), List.of(
                    text(connection, "SELECT country_code FROM catalog.wmi WHERE wmi = 'WDD'"),
                    text(connection, "SELECT country_code FROM catalog.wmi WHERE wmi = 'JTD'"),
                    text(connection, "SELECT country_code FROM catalog.wmi WHERE wmi = 'ZSG'"),
                    text(connection, "SELECT country_code FROM catalog.wmi WHERE wmi = '3X1'"),
                    text(connection, "SELECT country_code FROM catalog.wmi WHERE wmi = 'VYF'")),
                    "ISO 3780 by the first two characters, not the address that vPIC publishes ('US' for WDD)");
            assertEquals("TOYOTA.LAND-CRUISER-PRADO", text(connection, "SELECT resolved_code FROM catalog.pending"
                    + " WHERE level = 'MODEL' AND proposed_code = 'TOYOTA.PRADO' AND status = 'MAPPED'"),
                    "the spellings of Costa Rica are aliases");
            connection.setAutoCommit(false);
            try {
                assertThrows(SQLException.class, () -> connection.createStatement().executeUpdate(
                        "INSERT INTO catalog.make (code, name, vehicle_types, source, active, created_at, created_by,"
                                + " updated_at, updated_by) VALUES ('toyota motor', 'x', 'AUTOMOVIL', 'MOTORIA',"
                                + " true, now(), 'it', now(), 'it')"), "make_code_ck rejects a malformed code");
            } finally {
                connection.rollback();
            }
        }
    }

    /** add-cobros-motoria: every status of the Java enums fits the CHECKs, and the money rules hold in the database. */
    @Test
    void chargesFollowTheMoneyRulesInTheDatabase() throws SQLException {
        String insert = "INSERT INTO payment.charge (id, purpose, reference_id, payer_id, amount, currency, description,"
                + " status, provider, expires_at, paid_at, refund_reason, created_at, created_by, updated_at, updated_by)"
                + " VALUES (gen_random_uuid(), ?, gen_random_uuid(), gen_random_uuid(), ?, 'CRC', 'it', ?, 'sandbox',"
                + " now(), ?, ?, now(), 'it', now(), 'it')";
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(insert)) {
                for (ai.motoria.common.domain.ChargePurpose purpose : ai.motoria.common.domain.ChargePurpose.values()) {
                    for (ai.motoria.payment.domain.ChargeStatus status : ai.motoria.payment.domain.ChargeStatus.values()) {
                        statement.setString(1, purpose.name());
                        statement.setBigDecimal(2, new BigDecimal("15000"));
                        statement.setString(3, status.name());
                        statement.setTimestamp(4, new java.sql.Timestamp(System.currentTimeMillis()));
                        statement.setString(5, "it");
                        statement.executeUpdate();
                    }
                }
                connection.setSavepoint();
                statement.setString(1, "INSPECTION");
                statement.setBigDecimal(2, BigDecimal.ZERO);
                statement.setString(3, "PENDING");
                java.sql.Savepoint zero = connection.setSavepoint();
                assertThrows(SQLException.class, statement::executeUpdate, "charge_amount_ck");
                connection.rollback(zero);
                statement.setBigDecimal(2, new BigDecimal("15000"));
                statement.setString(3, "PAID");
                statement.setTimestamp(4, null);
                java.sql.Savepoint unpaid = connection.setSavepoint();
                assertThrows(SQLException.class, statement::executeUpdate, "charge_paid_at_ck");
                connection.rollback(unpaid);
            }
            try (PreparedStatement duplicate = connection.prepareStatement("INSERT INTO payment.charge (id, purpose,"
                    + " reference_id, payer_id, amount, currency, description, status, provider, expires_at, created_at,"
                    + " created_by, updated_at, updated_by) VALUES (gen_random_uuid(), 'INSPECTION',"
                    + " '00000000-0000-0000-0000-000000000001', gen_random_uuid(), 1, 'CRC', 'it', 'PENDING', 'sandbox',"
                    + " now(), now(), 'it', now(), 'it')")) {
                duplicate.executeUpdate();
                assertThrows(SQLException.class, duplicate::executeUpdate, "ux_charge_open_reference");
            } finally {
                connection.rollback();
            }
            try (PreparedStatement event = connection.prepareStatement("INSERT INTO payment.provider_event (id, provider,"
                    + " event_id, type, outcome, received_at) VALUES (gen_random_uuid(), 'sandbox', ?, 'PAID', ?, now())")) {
                int n = 0;
                for (ai.motoria.payment.domain.ProviderEventOutcome outcome
                        : ai.motoria.payment.domain.ProviderEventOutcome.values()) {
                    event.setString(1, "e" + n++);
                    event.setString(2, outcome.name());
                    event.executeUpdate();
                }
                event.setString(1, "e0");
                event.setString(2, "PAID");
                assertThrows(SQLException.class, event::executeUpdate, "provider_event_provider_event_key");
            } finally {
                connection.rollback();
            }
        }
    }

    @Test
    void everyActionOfTheAuditTrailFitsTheChangeLog() throws SQLException {
        List<String> actions = List.of("CREATE_MAKE", "RENAME_MAKE", "ACTIVATE_MAKE", "DEACTIVATE_MAKE", "CREATE_MODEL",
                "RENAME_MODEL", "ACTIVATE_MODEL", "DEACTIVATE_MODEL", "CREATE_VERSION", "RENAME_VERSION",
                "ACTIVATE_VERSION", "DEACTIVATE_VERSION", "IMPORT_VERSIONS", "IMPORT_VERSIONS_DRY_RUN",
                "DECIDE_PENDING_APPROVED", "DECIDE_PENDING_MAPPED", "DECIDE_PENDING_REJECTED");
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try (PreparedStatement insert = connection.prepareStatement("INSERT INTO catalog.change_log (id, action,"
                    + " target, actor, occurred_at, created_at, created_by, updated_at, updated_by) VALUES"
                    + " (gen_random_uuid(), ?, 'TOYOTA', 'it', now(), now(), 'it', now(), 'it')")) {
                for (String action : actions) {
                    insert.setString(1, action);
                    insert.executeUpdate();
                }
                insert.setString(1, "set_make_active_true");
                assertThrows(SQLException.class, insert::executeUpdate, "change_log_action_ck");
            } finally {
                connection.rollback();
            }
        }
    }

    @Test
    void theNativeSqlOfTheSearchAndItsFacetsRunsOnTheRealSchema() throws SQLException {
        ListingSearchRequest request = new ListingSearchRequest();
        request.brand = List.of("Toyota");
        request.make = List.of("NISSAN");
        request.modelCode = List.of("TOYOTA.COROLLA");
        request.version = List.of("TOYOTA.COROLLA.2020.XEI");
        request.q = "corolla";
        ListingFilter filter = ListingSearchParser.parse(request, "CRC");
        List<ListingSearchSql.Statement> statements = new ArrayList<>(List.of(
                ListingSearchSql.searchIds(filter, ListingSort.RELEVANCE),
                ListingSearchSql.searchIds(filter, ListingSort.PRICE_ASC),
                ListingSearchSql.count(filter),
                ListingSearchSql.brandFacet(filter),
                ListingSearchSql.modelFacet(filter),
                ListingSearchSql.makeFacet(filter),
                ListingSearchSql.catalogModelFacet(filter),
                ListingSearchSql.versionFacet(filter),
                ListingSearchSql.flagFacets(filter),
                ListingSearchSql.certificationFacet(filter),
                ListingSearchSql.priceStats(filter),
                ListingSearchSql.rangeStats(filter)));
        for (ListingFacetGroup group : ListingFacetGroup.values()) {
            try {
                statements.add(ListingSearchSql.catalogFacet(group, filter));
            } catch (IllegalArgumentException notACatalogGroup) {
                // brand, model and the catalog codes have their own facet query
            }
        }
        MarketQuery market = new MarketQuery("CR", "CRC", null, "Toyota", "RAV4", null, List.of("SUV"), List.of(),
                List.of(), new BigDecimal("1000"), null, 2018, 2022, null, null, 365, true, 60);
        statements.add(ListingMarketSql.published(market));
        statements.add(ListingMarketSql.sold(market));
        try (Connection connection = connect()) {
            for (ListingSearchSql.Statement statement : statements) {
                assertDoesNotThrow(() -> run(connection, statement), statement.sql());
            }
        }
    }

    private static void run(Connection connection, ListingSearchSql.Statement statement) throws SQLException {
        List<Object> values = new ArrayList<>();
        Matcher matcher = PARAMETER.matcher(statement.sql());
        StringBuilder jdbc = new StringBuilder();
        while (matcher.find()) {
            String name = matcher.group(1);
            assertTrue(statement.parameters().containsKey(name), "unbound parameter :" + name);
            Object value = statement.parameters().get(name);
            String marks;
            if (value instanceof Collection<?> collection) {
                marks = String.join(", ", java.util.Collections.nCopies(Math.max(1, collection.size()), "?"));
                values.addAll(collection.isEmpty() ? java.util.Collections.singletonList(null) : collection);
            } else {
                marks = "?";
                values.add(value);
            }
            matcher.appendReplacement(jdbc, Matcher.quoteReplacement(marks));
        }
        matcher.appendTail(jdbc);
        try (PreparedStatement prepared = connection.prepareStatement(jdbc.toString())) {
            for (int i = 0; i < values.size(); i++) {
                Object value = values.get(i);
                prepared.setObject(i + 1, value instanceof Enum<?> e ? e.name() : value);
            }
            try (ResultSet ignored = prepared.executeQuery()) {
                // the statement must only parse, bind and run
            }
        }
    }

    private static int version(Path file) {
        String name = file.getFileName().toString();
        return Integer.parseInt(name.substring(1, name.indexOf("__")));
    }

    private static void collect(Pattern pattern, String sql, Set<String> into) {
        Matcher matcher = pattern.matcher(sql);
        while (matcher.find()) {
            into.add(matcher.group(1));
        }
    }

    private static Set<String> names(String query) throws SQLException {
        Set<String> result = new TreeSet<>();
        try (Connection connection = connect(); ResultSet rows = connection.createStatement().executeQuery(query)) {
            while (rows.next()) {
                result.add(rows.getString(1));
            }
        }
        return result;
    }

    private static long count(Connection connection, String table) throws SQLException {
        try (ResultSet rows = connection.createStatement().executeQuery("SELECT count(*) FROM " + table)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private static long scalar(Connection connection, String sql) throws SQLException {
        try (ResultSet rows = connection.createStatement().executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private static String text(Connection connection, String sql) throws SQLException {
        try (ResultSet rows = connection.createStatement().executeQuery(sql)) {
            return rows.next() ? rows.getString(1) : null;
        }
    }

}
