package ai.motoria.omniabrain.service;

import java.time.Duration;
import java.util.Optional;

/** Settings of the integration for tests, with test-only keys (never real values). */
public final class TestSettings {

    public static final String WEBHOOK_SECRET = "test-webhook-secret";
    public static final String OUTBOUND_SECRET = "test-outbound-secret";

    private TestSettings() {
    }

    public static OmniaBrainSettings of(boolean enabled, String adapter) {
        OmniaBrainSettings settings = new OmniaBrainSettings();
        settings.enabled = enabled;
        settings.adapter = adapter;
        settings.outboundSecret = Optional.of(OUTBOUND_SECRET);
        settings.webhookSecret = Optional.of(WEBHOOK_SECRET);
        settings.signatureHeader = "X-OmniaBrain-Signature";
        settings.timestampHeader = "X-OmniaBrain-Timestamp";
        settings.idempotencyHeader = "Idempotency-Key";
        settings.webhookTolerance = Duration.ofMinutes(5);
        settings.maxAttempts = 3;
        settings.backoffBase = Duration.ofSeconds(30);
        settings.backoffMax = Duration.ofHours(6);
        settings.batch = 20;
        settings.confirmWithin = Duration.ofHours(24);
        settings.jobsEnabled = true;
        settings.portalBaseUrl = "http://localhost:5173";
        settings.httpBaseUrl = Optional.of("https://omniabrain.test/api");
        settings.httpTimeout = Duration.ofSeconds(5);
        settings.apiKeyHeader = "Authorization";
        settings.apiKeyPrefix = "Bearer ";
        settings.apiKey = Optional.empty();
        settings.pathCustomers = "/customers";
        settings.pathCharges = "/charges";
        settings.pathRefunds = "/charges/{externalChargeId}/refunds";
        settings.pathUsage = "/usage-events";
        settings.pathAttribution = "/attribution-events";
        settings.pathTickets = "/tickets";
        settings.pathInsuranceQuotes = "/broker-nexus/quotes";
        settings.fieldChargeId = "id";
        settings.fieldPaymentUrl = "paymentUrl";
        settings.fieldConfirmed = "confirmed";
        return settings;
    }
}
