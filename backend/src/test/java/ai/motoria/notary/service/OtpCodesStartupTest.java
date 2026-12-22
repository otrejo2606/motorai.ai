package ai.motoria.notary.service;

import io.quarkus.runtime.LaunchMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Production does not start without the key of the hashes of the acceptance codes. */
class OtpCodesStartupTest {

    @Test
    void productionWithoutTheKeyDoesNotStart() {
        assertThrows(IllegalStateException.class, () -> OtpCodes.requireKey(LaunchMode.NORMAL, List.of("prod"), false));
        assertThrows(IllegalStateException.class, () -> OtpCodes.requireKey(LaunchMode.NORMAL, List.of(), false));
    }

    @Test
    void theKeyIsOptionalOnlyForTheDemoDevAndTests() {
        assertDoesNotThrow(() -> OtpCodes.requireKey(LaunchMode.NORMAL, List.of("prod"), true));
        assertDoesNotThrow(() -> OtpCodes.requireKey(LaunchMode.NORMAL, List.of("prod", "demo"), false));
        assertDoesNotThrow(() -> OtpCodes.requireKey(LaunchMode.DEVELOPMENT, List.of("dev"), false));
        assertDoesNotThrow(() -> OtpCodes.requireKey(LaunchMode.TEST, List.of("test"), false));
    }
}
