package ai.motoria.omniabrain.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

/**
 * Configuration of the OmniaBrain integration. Secrets (HMAC keys, API key) only come from the environment or the
 * secret manager, never from the repository (design D7).
 */
@ApplicationScoped
public class OmniaBrainSettings {

    public static final String MANUAL = "manual";
    public static final String HTTP = "http";
    public static final String SIMULATOR = "simulator";

    @ConfigProperty(name = "motoria.omniabrain.enabled", defaultValue = "false")
    boolean enabled;

    @ConfigProperty(name = "motoria.omniabrain.adapter", defaultValue = MANUAL)
    String adapter;

    @ConfigProperty(name = "motoria.omniabrain.outbound-secret")
    Optional<String> outboundSecret;

    @ConfigProperty(name = "motoria.omniabrain.webhook-secret")
    Optional<String> webhookSecret;

    @ConfigProperty(name = "motoria.omniabrain.signature-header", defaultValue = "X-OmniaBrain-Signature")
    String signatureHeader;

    @ConfigProperty(name = "motoria.omniabrain.timestamp-header", defaultValue = "X-OmniaBrain-Timestamp")
    String timestampHeader;

    @ConfigProperty(name = "motoria.omniabrain.idempotency-header", defaultValue = "Idempotency-Key")
    String idempotencyHeader;

    @ConfigProperty(name = "motoria.omniabrain.webhook-tolerance", defaultValue = "PT5M")
    Duration webhookTolerance;

    @ConfigProperty(name = "motoria.omniabrain.outbox.max-attempts", defaultValue = "8")
    int maxAttempts;

    @ConfigProperty(name = "motoria.omniabrain.outbox.backoff-base", defaultValue = "PT30S")
    Duration backoffBase;

    @ConfigProperty(name = "motoria.omniabrain.outbox.backoff-max", defaultValue = "PT6H")
    Duration backoffMax;

    @ConfigProperty(name = "motoria.omniabrain.outbox.batch", defaultValue = "20")
    int batch;

    @ConfigProperty(name = "motoria.omniabrain.reconciliation.confirm-within", defaultValue = "PT24H")
    Duration confirmWithin;

    @ConfigProperty(name = "motoria.omniabrain.jobs.enabled", defaultValue = "true")
    boolean jobsEnabled;

    @ConfigProperty(name = "motoria.omniabrain.portal-base-url", defaultValue = "http://localhost:5173")
    String portalBaseUrl;

    // ---- generic http adapter: every path and field is configurable so it can be mapped to OmniaBrain's API ----

    @ConfigProperty(name = "motoria.omniabrain.http.base-url")
    Optional<String> httpBaseUrl;

    @ConfigProperty(name = "motoria.omniabrain.http.timeout", defaultValue = "PT10S")
    Duration httpTimeout;

    @ConfigProperty(name = "motoria.omniabrain.http.api-key-header", defaultValue = "Authorization")
    String apiKeyHeader;

    @ConfigProperty(name = "motoria.omniabrain.http.api-key-prefix", defaultValue = "Bearer ")
    String apiKeyPrefix;

    @ConfigProperty(name = "motoria.omniabrain.http.api-key")
    Optional<String> apiKey;

    @ConfigProperty(name = "motoria.omniabrain.http.path.customers", defaultValue = "/customers")
    String pathCustomers;

    @ConfigProperty(name = "motoria.omniabrain.http.path.charges", defaultValue = "/charges")
    String pathCharges;

    @ConfigProperty(name = "motoria.omniabrain.http.path.refunds", defaultValue = "/charges/{externalChargeId}/refunds")
    String pathRefunds;

    @ConfigProperty(name = "motoria.omniabrain.http.path.usage", defaultValue = "/usage-events")
    String pathUsage;

    @ConfigProperty(name = "motoria.omniabrain.http.path.attribution", defaultValue = "/attribution-events")
    String pathAttribution;

    @ConfigProperty(name = "motoria.omniabrain.http.path.tickets", defaultValue = "/tickets")
    String pathTickets;

    @ConfigProperty(name = "motoria.omniabrain.http.path.settlements", defaultValue = "/settlements")
    String pathSettlements;

    /** TODO(Broker Nexus): provisional path of the online insurance quotes until its documentation arrives. */
    @ConfigProperty(name = "motoria.omniabrain.http.path.insurance-quotes", defaultValue = "/broker-nexus/quotes")
    String pathInsuranceQuotes;

    @ConfigProperty(name = "motoria.omniabrain.http.field.charge-id", defaultValue = "id")
    String fieldChargeId;

    @ConfigProperty(name = "motoria.omniabrain.http.field.payment-url", defaultValue = "paymentUrl")
    String fieldPaymentUrl;

    @ConfigProperty(name = "motoria.omniabrain.http.field.confirmed", defaultValue = "confirmed")
    String fieldConfirmed;

    private volatile String ephemeralSecret;

    public boolean enabled() {
        return enabled;
    }

    public String adapter() {
        String value = adapter == null || adapter.isBlank() ? MANUAL : adapter.trim().toLowerCase(Locale.ROOT);
        return value;
    }

    public boolean simulator() {
        return enabled && SIMULATOR.equals(adapter());
    }

    public Optional<String> outboundSecret() {
        return outboundSecret.filter(value -> !value.isBlank()).or(this::simulatorSecret);
    }

    /**
     * Key of the inbound signature. The simulator, which signs its own webhooks, uses a random key of the process when
     * none is configured; any other adapter without a key rejects every webhook.
     */
    public Optional<String> webhookSecret() {
        return webhookSecret.filter(value -> !value.isBlank()).or(this::simulatorSecret);
    }

    private Optional<String> simulatorSecret() {
        if (!SIMULATOR.equals(adapter())) {
            return Optional.empty();
        }
        if (ephemeralSecret == null) {
            synchronized (this) {
                if (ephemeralSecret == null) {
                    byte[] bytes = new byte[32];
                    new SecureRandom().nextBytes(bytes);
                    ephemeralSecret = HexFormat.of().formatHex(bytes);
                }
            }
        }
        return Optional.of(ephemeralSecret);
    }

    public String signatureHeader() {
        return signatureHeader;
    }

    public String timestampHeader() {
        return timestampHeader;
    }

    public String idempotencyHeader() {
        return idempotencyHeader;
    }

    public Duration webhookTolerance() {
        return webhookTolerance;
    }

    public int maxAttempts() {
        return Math.max(1, maxAttempts);
    }

    public Duration backoffBase() {
        return backoffBase;
    }

    public Duration backoffMax() {
        return backoffMax;
    }

    public int batch() {
        return Math.min(Math.max(1, batch), 200);
    }

    public Duration confirmWithin() {
        return confirmWithin;
    }

    public boolean jobsEnabled() {
        return enabled && jobsEnabled;
    }

    public String portalUrl(String path) {
        return portalBaseUrl.replaceAll("/+$", "") + path;
    }

    public Optional<String> httpBaseUrl() {
        return httpBaseUrl.filter(value -> !value.isBlank()).map(value -> value.replaceAll("/+$", ""));
    }

    public Duration httpTimeout() {
        return httpTimeout;
    }

    public String apiKeyHeader() {
        return apiKeyHeader;
    }

    public String apiKeyPrefix() {
        return apiKeyPrefix;
    }

    public Optional<String> apiKey() {
        return apiKey.filter(value -> !value.isBlank());
    }

    public String pathInsuranceQuotes() {
        return pathInsuranceQuotes;
    }

    public String pathCustomers() {
        return pathCustomers;
    }

    public String pathCharges() {
        return pathCharges;
    }

    public String pathRefunds() {
        return pathRefunds;
    }

    public String pathUsage() {
        return pathUsage;
    }

    public String pathAttribution() {
        return pathAttribution;
    }

    public String pathTickets() {
        return pathTickets;
    }

    public String pathSettlements() {
        return pathSettlements;
    }

    public String fieldChargeId() {
        return fieldChargeId;
    }

    public String fieldPaymentUrl() {
        return fieldPaymentUrl;
    }

    public String fieldConfirmed() {
        return fieldConfirmed;
    }
}
