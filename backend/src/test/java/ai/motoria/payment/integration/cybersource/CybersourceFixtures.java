package ai.motoria.payment.integration.cybersource;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/** Test-only credentials (made up): never a real key. */
final class CybersourceFixtures {

    static final String SECRET = "0123456789abcdef0123456789abcdef";
    static final String ACCESS_KEY = "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6";
    static final String PROFILE_ID = "0FFEAFFB-8171-4F34-A22D-1CD38A28A384";
    static final String OLD_SECRET = "fedcba9876543210fedcba9876543210";
    static final String OLD_ACCESS_KEY = "00000000000000000000000000000old";
    /** Base64 of "motoria-test-shared-secret-32by". */
    static final String REST_SECRET = "bW90b3JpYS10ZXN0LXNoYXJlZC1zZWNyZXQtMzJieQ==";
    static final String CHARGE = "5b0e6a3c-2a4d-4f7e-9b1a-0c3d5e7f9a11";

    private CybersourceFixtures() {
    }

    static CybersourceProfile crc() {
        return new CybersourceProfile("crc", Set.of("CRC"), "motoria_test", PROFILE_ID, ACCESS_KEY, SECRET,
                OLD_ACCESS_KEY, OLD_SECRET, "key-123", REST_SECRET, true);
    }

    static CybersourceProfile usd() {
        return new CybersourceProfile("usd", Set.of("USD"), "motoria_usd", "11111111-2222-3333-4444-555555555555",
                "b1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6", "usd-secret-usd-secret-usd-secret", null, null, "key-456",
                REST_SECRET, true);
    }

    static CybersourceSettings settings(String restBaseUrl, String restAuth) {
        return new CybersourceSettings("test", CybersourceSettings.TEST_CHECKOUT, restBaseUrl, restAuth,
                "https://motoria.example/api/payments/returns/cybersource",
                "https://motoria.example/api/payments/webhooks/cybersource", "es-mx", "en-us", Duration.ofSeconds(5),
                List.of(crc(), usd()));
    }
}
