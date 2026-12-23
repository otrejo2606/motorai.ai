package ai.motoria.common.config;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Guards the security settings of the main application.properties (deploy review, M1, M2, B6, B7). */
class SecurityConfigurationTest {

    static final Properties CONFIG = new Properties();

    @BeforeAll
    static void load() throws Exception {
        try (Reader reader = Files.newBufferedReader(Path.of("src/main/resources/application.properties"))) {
            CONFIG.load(reader);
        }
    }

    @Test
    void tokensMustBeIssuedForThisApi() {
        assertEquals("motoria-backend", CONFIG.getProperty("quarkus.oidc.token.audience"));
    }

    @Test
    void corsWithoutCredentialsAndWithTheProductionDomains() {
        assertNull(CONFIG.getProperty("quarkus.http.cors.access-control-allow-credentials"));
        assertEquals("https://motoriacr.com,https://admin.motoriacr.com", CONFIG.getProperty("quarkus.http.cors.origins"));
    }

    @Test
    void internalEndpointsStayOffThePublicPort() {
        assertEquals("true", CONFIG.getProperty("quarkus.management.enabled"));
        assertEquals("false", CONFIG.getProperty("%prod.quarkus.smallrye-openapi.enabled"));
        assertEquals("false", CONFIG.getProperty("%prod.quarkus.swagger-ui.enabled"));
    }

    @Test
    void s3ServerSideEncryptionIsOnInProduction() {
        assertEquals("${MOTORIA_S3_SSE:AES256}", CONFIG.getProperty("%prod.motoria.media.s3.server-side-encryption"));
        assertFalse(CONFIG.getProperty("%demo.motoria.media.s3.server-side-encryption", "").contains("AES256"));
    }
}
