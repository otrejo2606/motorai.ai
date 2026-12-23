package ai.motoria.common.telemetry;

import ai.motoria.common.security.DailyQuota;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientErrorResourceTest {

    static final String ID = "3f2b8c1e-1111-4222-8333-444455556666";

    final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    static ClientErrorReport report(String app, String kind, String message) {
        return new ClientErrorReport(app, "1.4.2", ID, ID, kind, "Error", message, "Error: x\n    at y (app.js:1:2)",
                null, "/vehiculos/:id", "es", "Mozilla/5.0", "2026-12-23T18:00:00.000Z");
    }

    @Test
    void acceptsAReportAndAnswers204() {
        assertEquals(204, new ClientErrorResource().report(report("portal-cliente", "render", "pantalla rota")).getStatus());
    }

    @Test
    void aValidReportHasNoViolations() {
        assertTrue(validator.validate(report("backoffice", "chunk", "Failed to fetch dynamically imported module")).isEmpty());
    }

    @Test
    void unknownAppKindAndOversizedFieldsAreRejected() {
        assertFalse(validator.validate(report("otra-app", "render", "x")).isEmpty());
        assertFalse(validator.validate(report("portal-cliente", "cualquiera", "x")).isEmpty());
        assertFalse(validator.validate(report("portal-cliente", "render", "x".repeat(501))).isEmpty());
        assertFalse(validator.validate(new ClientErrorReport("portal-cliente", "1.0", "no-es-uuid", ID, "error", null,
                null, null, null, null, null, null, null)).isEmpty());
        assertFalse(validator.validate(new ClientErrorReport("portal-cliente", "v 1\nforged", ID, ID, "error", null,
                null, null, null, null, null, null, null)).isEmpty());
    }

    @Test
    void textFromTheBrowserCannotForgeLogLines() {
        assertEquals("a | frontend.error app=falso", ClientErrorResource.oneLine("a\r\nfrontend.error app=falso"));
        assertEquals("a b", ClientErrorResource.oneLine("a\u0000b"));
        assertEquals("-", ClientErrorResource.oneLine(null));
        assertEquals("-", ClientErrorResource.oneLine("  "));
    }

    @Test
    void isPublicAndHasADailyQuotaConfigured() throws Exception {
        assertNotNull(ClientErrorResource.class.getAnnotation(PermitAll.class));
        DailyQuota quota = ClientErrorResource.class.getDeclaredMethod("report", ClientErrorReport.class)
                .getAnnotation(DailyQuota.class);
        assertNotNull(quota);
        assertEquals("client-error-reports", quota.value());
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            properties.load(in);
        }
        String configured = properties.getProperty("motoria.rate-limit.daily.client-error-reports");
        assertNotNull(configured);
        assertTrue(configured.endsWith(":" + quota.defaultLimit() + "}"), configured);
    }
}
