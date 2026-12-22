package ai.motoria.common.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Production must not baseline a non-empty database that has no Flyway history: it would be marked as «already at V1»
 * and every later migration would run on top of an unknown schema.
 */
class ProductionFlywayConfigTest {

    @Test
    void productionDoesNotBaselineOnMigrate() throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(Path.of("src/main/resources/application.properties"),
                StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        assertEquals("false", properties.getProperty("%prod.quarkus.flyway.baseline-on-migrate"));
        assertEquals("true", properties.getProperty("quarkus.flyway.migrate-at-start"));
    }
}
