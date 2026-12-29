package ai.motoria.payment.integration.facturero;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.payment.integration.PaymentGateway;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.Config;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Facturero CR as a payment provider (add-pagos-facturero), used for the purposes of {@code motoria.facturero.purposes}
 * beside the general provider.
 * <ol>
 *   <li>{@link #createCheckout}: a CHECKOUT pre-invoice whose {@code saleRef} is the charge id; the payer goes to its
 *       payment page and Facturero issues the electronic ticket once paid.</li>
 *   <li>{@link #parseWebhook}: the signed callback.</li>
 *   <li>{@link #lookup}: asks Facturero (and Facturero asks CyberSource) when the callback did not arrive.</li>
 *   <li>{@link #refund}: idempotent by {@link RefundRequest#key()}. The credit note is issued by a person.</li>
 * </ol>
 * Provider reference: {@code <clave>:<pay token>}. Errors never include the response body or the key.
 */
@ApplicationScoped
public class FactureroPaymentGateway implements PaymentGateway {

    public static final String NAME = "facturero";
    static final String SIGNATURE_HEADER = "X-Facturero-Signature";
    static final Duration SIGNATURE_TOLERANCE = Duration.ofMinutes(5);
    private static final BigDecimal VAT_RATE = new BigDecimal("13");
    private static final BigDecimal VAT_FACTOR = new BigDecimal("1.13");
    private static final String PAID = "PAID";
    private static final String ACCEPTED = "ACEPTADO";

    @Inject
    Config config;

    @Inject
    ObjectMapper objectMapper;

    @Inject
    UserContactPort contacts;

    private volatile FactureroSettings settings;
    Clock clock = Clock.systemUTC();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    public FactureroPaymentGateway() {
    }

    /** For tests: explicit collaborators. */
    FactureroPaymentGateway(FactureroSettings settings, ObjectMapper objectMapper, UserContactPort contacts,
                            Clock clock) {
        this.settings = settings;
        this.objectMapper = objectMapper;
        this.contacts = contacts;
        this.clock = clock;
    }

    FactureroSettings settings() {
        FactureroSettings current = settings;
        if (current == null) {
            current = FactureroSettings.read(config);
            settings = current;
        }
        return current;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean dedicated() {
        return !settings().purposes().isEmpty() || !settings().unknown().isEmpty();
    }

    @Override
    public boolean takes(ChargePurpose purpose) {
        return settings().purposes().contains(purpose);
    }

    @Override
    public void checkConfiguration() {
        List<String> problems = settings().problems();
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Facturero is not configured: " + String.join("; ", problems));
        }
        if (!settings().live()) {
            Log.warn("Facturero runs with its TEST key: no real money moves.");
        }
    }

    @Override
    public boolean reconcilable() {
        return true;
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        if (request.purpose() == null || !FactureroSettings.ALLOWED.contains(request.purpose())) {
            throw new IllegalArgumentException("Facturero does not take " + request.purpose());
        }
        if (!"CRC".equals(request.currency())) {
            throw new IllegalArgumentException("Facturero only takes CRC");
        }
        Answer answer = call("POST", "/v1/comprobantes", request.chargeId().toString(), preInvoice(request));
        if (answer.status() != 200) {
            throw new IllegalStateException("Facturero answered HTTP " + answer.status() + " to the checkout");
        }
        JsonNode created = answer.body();
        String clave = text(created, "clave");
        String token = text(created, "payToken");
        // The page charges totalVoucher: the payer is only redirected there if it is exactly the amount of the charge.
        if (!clave.matches("[0-9]{50}") || !isUuid(token)
                || !request.chargeId().toString().equals(text(created, "saleRef"))
                || amount(created, "totalVoucher").compareTo(request.amount()) != 0
                || created.path("livemode").asBoolean(!settings().live()) != settings().live()) {
            throw new IllegalStateException("Facturero created a checkout that does not match the charge");
        }
        return new Checkout(clave + ":" + token, settings().baseUrl() + "/v1/pay/" + token);
    }

    /** The fee includes VAT: the net price is taken out of it with the five decimals of the electronic receipt. */
    private ObjectNode preInvoice(CheckoutRequest request) {
        ObjectNode body = objectMapper.createObjectNode();
        // Electronic ticket (04): Motoria does not share the buyer's identity number, which an invoice (01) needs.
        body.put("docType", "04");
        body.put("modality", "CHECKOUT");
        body.put("currency", request.currency());
        body.put("saleRef", request.chargeId().toString());
        body.put("returnUrl", request.returnUrl());
        if (request.expiresAt() != null) {
            body.put("expiresAt", request.expiresAt().toString());
        }
        UserContactSnapshot contact = request.payerId() == null ? null
                : contacts.findContact(request.payerId()).orElse(null);
        if (contact != null && contact.email() != null && !contact.email().isBlank()) {
            // Facturero mails the receipt to the buyer.
            ObjectNode receiver = body.putObject("receiver");
            receiver.put("name", contact.fullName());
            receiver.put("email", contact.email());
        }
        body.putArray("paymentMethods").addObject().put("type", "02");
        ObjectNode line = body.putArray("lines").addObject();
        line.put("cabys", settings().cabys());
        line.put("detail", request.description());
        line.put("quantity", 1);
        line.put("unit", "Sp");
        line.put("unitPrice", request.amount().divide(VAT_FACTOR, 5, RoundingMode.HALF_UP));
        line.putArray("taxes").addObject().put("code", "01").put("rateCode", "08").put("rate", VAT_RATE);
        return body;
    }

    @Override
    public GatewayEvent parseWebhook(Map<String, String> headers, byte[] body) {
        verify(headers, body);
        JsonNode event;
        try {
            event = objectMapper.readTree(body);
        } catch (IOException exception) {
            throw new InvalidSignatureException("Unreadable event");
        }
        String id = text(event, "id");
        if (id.isEmpty() || id.length() > 100) {
            throw new InvalidSignatureException("Event without id");
        }
        JsonNode data = event.path("data");
        // Null for the test event (ping) or for a sale that is not a charge of Motoria: recorded and ignored.
        UUID chargeId = isUuid(text(data, "saleRef")) ? UUID.fromString(text(data, "saleRef")) : null;
        if (chargeId != null && "payment.paid".equals(text(event, "type"))) {
            Optional<GatewayEvent> paid = paid(chargeId, data, event.path("livemode").asBoolean(false), "amount",
                    "invoiceStatus");
            if (paid.isPresent()) {
                return paid.get();
            }
        }
        String invoice = "invoice.accepted".equals(text(event, "type")) ? text(data, "clave") : null;
        return new GatewayEvent(id, EventType.NOTICE, chargeId, null, null, null, invoice);
    }

    private void verify(Map<String, String> headers, byte[] body) {
        String header = headers.entrySet().stream()
                .filter(entry -> SIGNATURE_HEADER.equalsIgnoreCase(entry.getKey())).map(Map.Entry::getValue)
                .findFirst().orElseThrow(() -> new InvalidSignatureException("Missing signature"));
        String time = "";
        String signature = "";
        for (String part : header.split(",")) {
            String value = part.trim();
            if (value.startsWith("t=")) {
                time = value.substring(2);
            } else if (value.startsWith("v1=")) {
                signature = value.substring(3);
            }
        }
        if (!time.matches("[0-9]{1,12}")) {
            throw new InvalidSignatureException("Malformed signature");
        }
        byte[] expected = sign(settings().webhookSecret(), time, body).getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.US_ASCII))) {
            throw new InvalidSignatureException("Signature does not verify");
        }
        if (Math.abs(clock.instant().getEpochSecond() - Long.parseLong(time)) > SIGNATURE_TOLERANCE.toSeconds()) {
            throw new InvalidSignatureException("Signature out of time");
        }
    }

    /** HMAC-SHA256 of {@code <seconds>.<body>}, in hexadecimal. */
    static String sign(String secret, String time, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((time + ".").getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC not available", exception);
        }
    }

    @Override
    public Optional<GatewayEvent> lookup(LookupRequest request) {
        String[] reference = reference(request.providerRef());
        JsonNode receipt = receipt(reference[0]);
        if (!PAID.equals(text(receipt, "paymentStatus"))) {
            // The status page makes Facturero ask CyberSource; the receipt then tells the result.
            Answer status = call("GET", "/v1/pay/" + reference[1] + "/status", null, null);
            if (status.status() != 200) {
                throw new IllegalStateException("Facturero answered HTTP " + status.status() + " to the status");
            }
            if (!status.body().path("verified").asBoolean(true)) {
                throw new IllegalStateException("Facturero could not ask the card processor");
            }
            receipt = receipt(reference[0]);
        }
        if (!request.chargeId().toString().equals(text(receipt, "saleRef"))
                || !PAID.equals(text(receipt, "paymentStatus"))) {
            return Optional.empty();
        }
        return paid(request.chargeId(), receipt, receipt.path("livemode").asBoolean(false), "totalVoucher", "status");
    }

    /**
     * The payment, with the same event id from the callback and from the lookup so it is applied once. Empty when it was
     * not made in the environment of the key: a sandbox card never pays for a real service.
     */
    private Optional<GatewayEvent> paid(UUID chargeId, JsonNode data, boolean livemode, String amountField,
                                        String invoiceField) {
        String environment = text(data, "paymentEnvironment");
        boolean live = settings().live();
        if (livemode != live || (live && !"PROD".equals(environment))) {
            Log.errorv("payment.facturero.wrong_environment charge={0} livemode={1} environment={2}", chargeId, livemode,
                    environment);
            return Optional.empty();
        }
        String clave = text(data, "clave");
        return Optional.of(new GatewayEvent("paid:" + clave, EventType.PAID, chargeId, null, amount(data, amountField),
                text(data, "currency"), ACCEPTED.equals(text(data, invoiceField)) ? clave : null));
    }

    @Override
    public RefundResult refund(RefundRequest request) {
        String clave = reference(request.providerRef())[0];
        ObjectNode body = objectMapper.createObjectNode();
        body.put("amount", request.amount());
        body.put("reason", "Motoria " + request.key());
        Answer answer = call("POST", "/v1/comprobantes/" + clave + "/refund", request.key(), body);
        if (answer.status() == 200) {
            Log.warnv("payment.facturero.credit_note_required charge={0} receipt={1}: issue the credit note in Facturero",
                    request.chargeId(), clave);
            return new RefundResult(true, "refunded");
        }
        String state = text(receipt(clave), "paymentStatus");
        if ("REFUNDED".equals(state) || "VOIDED".equals(state)) {
            // A person gave everything back in Facturero or CyberSource.
            return new RefundResult(true, "already returned");
        }
        return new RefundResult(false, "refund HTTP " + answer.status() + " " + text(answer.body(), "code"));
    }

    private JsonNode receipt(String clave) {
        Answer answer = call("GET", "/v1/comprobantes/" + clave, null, null);
        if (answer.status() != 200) {
            throw new IllegalStateException("Facturero answered HTTP " + answer.status() + " to the receipt");
        }
        return answer.body();
    }

    private record Answer(int status, JsonNode body) {
    }

    private Answer call(String method, String path, String idempotencyKey, ObjectNode json) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(settings().baseUrl() + path))
                    .timeout(settings().httpTimeout())
                    .header("X-API-Key", settings().apiKey())
                    .header("Accept", "application/json");
            if (idempotencyKey != null) {
                request.header("Idempotency-Key", idempotencyKey);
            }
            if (json == null) {
                request.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                request.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofByteArray(objectMapper.writeValueAsBytes(json)));
            }
            HttpResponse<byte[]> response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            return new Answer(response.statusCode(), read(response.body()));
        } catch (IOException exception) {
            throw new IllegalStateException("Facturero is not reachable", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted", exception);
        }
    }

    private JsonNode read(byte[] body) {
        try {
            JsonNode node = body == null || body.length == 0 ? null : objectMapper.readTree(body);
            return node == null ? objectMapper.createObjectNode() : node;
        } catch (IOException exception) {
            return objectMapper.createObjectNode();
        }
    }

    private static String[] reference(String value) {
        String[] parts = value == null ? new String[0] : value.split(":");
        if (parts.length != 2 || !parts[0].matches("[0-9]{50}") || !isUuid(parts[1])) {
            throw new IllegalStateException("Not a Facturero charge");
        }
        return parts;
    }

    private static boolean isUuid(String value) {
        return value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isValueNode() && !value.isNull() ? value.asText() : "";
    }

    /** Zero when missing or unreadable: it never matches the amount of a charge. */
    private static BigDecimal amount(JsonNode node, String field) {
        try {
            return new BigDecimal(text(node, field)).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException exception) {
            return BigDecimal.ZERO;
        }
    }
}
