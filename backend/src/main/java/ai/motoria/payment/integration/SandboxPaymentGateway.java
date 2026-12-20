package ai.motoria.payment.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Development provider: the checkout is a page of the portal (/payments/{chargeId}) and webhooks are signed with
 * HMAC-SHA256 over the raw body (header {@code X-Sandbox-Signature}, hex). Refunds are accepted at once. It never moves
 * money; {@code PaymentProviderGuard} refuses it in the prod profile.
 */
@ApplicationScoped
public class SandboxPaymentGateway implements PaymentGateway {

    public static final String NAME = "sandbox";
    static final String SIGNATURE_HEADER = "x-sandbox-signature";

    @ConfigProperty(name = "motoria.payment.sandbox.secret")
    Optional<String> secret;

    @ConfigProperty(name = "motoria.payment.checkout-base-url", defaultValue = "http://localhost:5173")
    String checkoutBaseUrl;

    @Inject
    ObjectMapper objectMapper;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean simulated() {
        return true;
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        String reference = "sbx_" + request.chargeId();
        return new Checkout(reference, checkoutBaseUrl.replaceAll("/+$", "") + "/payments/" + request.chargeId());
    }

    @Override
    public GatewayEvent parseWebhook(Map<String, String> headers, byte[] body) {
        String provided = headers.entrySet().stream()
                .filter(entry -> SIGNATURE_HEADER.equalsIgnoreCase(entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseThrow(() -> new InvalidSignatureException("Missing signature"));
        byte[] expected = sign(body).getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(expected, provided.trim().toLowerCase().getBytes(StandardCharsets.US_ASCII))) {
            throw new InvalidSignatureException("Signature does not verify");
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            return new GatewayEvent(
                    text(node, "eventId"),
                    EventType.valueOf(text(node, "type")),
                    UUID.fromString(text(node, "chargeId")),
                    text(node, "providerRef"),
                    new BigDecimal(text(node, "amount")),
                    text(node, "currency"));
        } catch (IOException | IllegalArgumentException | NullPointerException exception) {
            throw new InvalidSignatureException("Unreadable event");
        }
    }

    @Override
    public RefundResult refund(String providerRef, BigDecimal amount, String currency) {
        return new RefundResult(true, "sandbox");
    }

    /** Signature the sandbox expects for a body; used by tests and by the simulated payment. */
    public String sign(byte[] body) {
        String key = secret.filter(value -> !value.isBlank())
                .orElseThrow(() -> new IllegalStateException("motoria.payment.sandbox.secret is not configured"));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC not available", exception);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw new IllegalArgumentException("Missing " + field);
        }
        return value.asText();
    }
}
