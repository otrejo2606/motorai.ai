package ai.motoria.postgres;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The seeds of the demo load, in the order of the {@code seed} service of {@code deploy/demo/docker-compose.yml}, on
 * the schema that Flyway builds (audit finding 9). A clash between two files (the same plate, code or id), a column
 * that a migration renamed or a CHECK that a seed no longer meets failed only when the demo was started.
 * <p>
 * The seeds get a database of their own on the same server ({@value #DATABASE}, dropped and created again on every
 * run), so the other tests keep the schema without rows. Each file runs as psql runs it with ON_ERROR_STOP: statement
 * by statement, autocommit, stopping at the first error.
 */
@Tag(PostgresIt.TAG)
class DemoSeedsPostgresTest {

    static final String DATABASE = "motoria_seeds_it";
    private static final Path DEMO = Path.of("..", "deploy", "demo");
    private static final Pattern SEED_FILE = Pattern.compile("\"/seed/([a-z0-9-]+[.]sql)\"");

    private static String url;

    @BeforeAll
    static void migrateAnEmptyDatabase() throws SQLException {
        try (Connection connection = DriverManager.getConnection(PostgresIt.url(), PostgresIt.user(),
                PostgresIt.password()); Statement statement = connection.createStatement()) {
            // A constant name ending in _it, of this test only.
            statement.execute("DROP DATABASE IF EXISTS " + DATABASE + " WITH (FORCE)");
            statement.execute("CREATE DATABASE " + DATABASE);
        }
        url = PostgresIt.urlOfDatabase(DATABASE);
        Flyway.configure().dataSource(url, PostgresIt.user(), PostgresIt.password())
                .locations("classpath:db/migration", "classpath:db/reference").baselineOnMigrate(true).baselineVersion("1").load().migrate();
    }

    @Test
    void everySeedOfTheDemoLoadsInTheOrderOfTheCompose() throws IOException, SQLException {
        List<String> files = seedFilesInOrder();
        assertTrue(files.size() >= 11, "seed files of the compose: " + files);
        assertEquals("seed.sql", files.get(0));
        try (java.util.stream.Stream<Path> present = Files.list(DEMO.resolve("seed"))) {
            List<String> notLoaded = present.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".sql") && !files.contains(name)).sorted().toList();
            assertEquals(List.of(), notLoaded, "seed files that the compose never loads");
        }
        try (Connection connection = DriverManager.getConnection(url, PostgresIt.user(), PostgresIt.password())) {
            for (String file : files) {
                String sql = Files.readString(DEMO.resolve("seed").resolve(file), StandardCharsets.UTF_8);
                try (Statement statement = connection.createStatement()) {
                    // The driver splits the file into its statements (dollar quoting included) and stops at the
                    // first one that fails, as psql does with ON_ERROR_STOP.
                    statement.execute(sql);
                } catch (SQLException exception) {
                    fail(file + " does not load after " + files.subList(0, files.indexOf(file)) + ": "
                            + exception.getMessage());
                }
            }
            // The demo is what the seeds say it is: published listings, and no plate twice.
            assertTrue(scalar(connection, "SELECT count(*) FROM listing.listing WHERE status = 'PUBLISHED'") > 20);
            assertEquals(0, scalar(connection, "SELECT count(*) FROM (SELECT plate FROM vehicle.vehicle"
                    + " WHERE plate IS NOT NULL GROUP BY country_code, plate HAVING count(*) > 1) repeated"));
        }
    }

    /** The files of the command of the {@code seed} service, in its order. */
    static List<String> seedFilesInOrder() throws IOException {
        List<String> lines = Files.readAllLines(DEMO.resolve("docker-compose.yml"), StandardCharsets.UTF_8);
        boolean inSeed = false;
        for (String line : lines) {
            if (line.matches("  [a-z0-9-]+:\\s*")) {
                inSeed = line.trim().equals("seed:");
            }
            if (inSeed && line.trim().startsWith("command:")) {
                List<String> files = new ArrayList<>();
                Matcher matcher = SEED_FILE.matcher(line);
                while (matcher.find()) {
                    files.add(matcher.group(1));
                }
                return files;
            }
        }
        return List.of();
    }

    private static long scalar(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
