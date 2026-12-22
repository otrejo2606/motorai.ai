package ai.motoria.common.security;

import ai.motoria.inspection.rest.InspectionResource;
import ai.motoria.inspection.rest.TiveCardResource;
import ai.motoria.listing.rest.ListingResource;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Security re-check P3: the AI copy suggestions, the TIVE card preview and the OBD report preview call paid models or
 * parse uploads, so each has a daily quota per user, configurable with motoria.rate-limit.daily.*.
 */
class ExpensiveEndpointQuotasTest {

    @Test
    void copySuggestionsTivePreviewAndObdPreviewHaveADailyQuota() throws Exception {
        assertQuota(ListingResource.class, "copySuggestions", "listing-copy-suggestions", 20);
        assertQuota(TiveCardResource.class, "preview", "tive-previews", 10);
        assertQuota(InspectionResource.class, "previewObdReport", "obd-previews", 30);
    }

    private static void assertQuota(Class<?> resource, String methodName, String name, int limit) throws Exception {
        Method method = Arrays.stream(resource.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(methodName))
                .findFirst()
                .orElseThrow();
        DailyQuota quota = method.getAnnotation(DailyQuota.class);
        assertNotNull(quota, resource.getSimpleName() + "." + methodName + " needs @DailyQuota");
        assertEquals(name, quota.value());
        assertEquals(limit, quota.defaultLimit());
        Properties properties = new Properties();
        // The main configuration (the test profile has its own application.properties on the classpath).
        try (InputStream in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            properties.load(in);
        }
        String configured = properties.getProperty("motoria.rate-limit.daily." + name);
        assertNotNull(configured, "motoria.rate-limit.daily." + name + " is not configured");
        assertTrue(configured.endsWith(":" + limit + "}"), configured);
    }
}
