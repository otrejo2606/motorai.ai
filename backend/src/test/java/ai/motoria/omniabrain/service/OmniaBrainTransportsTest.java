package ai.motoria.omniabrain.service;

import io.quarkus.runtime.LaunchMode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** add-integracion-omniabrain: no simulator in production, no http adapter without its configuration. */
class OmniaBrainTransportsTest {

    private static OmniaBrainTransports transports(boolean enabled, String adapter) {
        OmniaBrainTransports transports = new OmniaBrainTransports();
        transports.settings = TestSettings.of(enabled, adapter);
        return transports;
    }

    @Test
    void disabledIntegrationChecksNothing() {
        assertDoesNotThrow(() -> transports(false, "whatever").validate(LaunchMode.NORMAL, List.of("prod")));
    }

    @Test
    void simulatorIsRefusedInProductionUnlessTheDemoProfile() {
        assertThrows(IllegalStateException.class,
                () -> transports(true, "simulator").validate(LaunchMode.NORMAL, List.of("prod")));
        assertDoesNotThrow(() -> transports(true, "simulator").validate(LaunchMode.NORMAL, List.of("prod", "demo")));
        assertDoesNotThrow(() -> transports(true, "simulator").validate(LaunchMode.DEVELOPMENT, List.of("dev")));
    }

    @Test
    void httpNeedsBaseUrlAndKeysAndUnknownAdaptersFail() {
        OmniaBrainTransports http = transports(true, "http");
        assertDoesNotThrow(() -> http.validate(LaunchMode.NORMAL, List.of("prod")));
        http.settings.httpBaseUrl = Optional.empty();
        assertThrows(IllegalStateException.class, () -> http.validate(LaunchMode.NORMAL, List.of("prod")));
        assertThrows(IllegalStateException.class,
                () -> transports(true, "ftp").validate(LaunchMode.NORMAL, List.of("prod")));
        assertDoesNotThrow(() -> transports(true, "manual").validate(LaunchMode.NORMAL, List.of("prod")));
    }
}
