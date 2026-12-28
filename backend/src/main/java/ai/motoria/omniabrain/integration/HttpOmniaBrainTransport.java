package ai.motoria.omniabrain.integration;

import ai.motoria.common.port.ExternalChargePort.ChargeLink;
import ai.motoria.common.port.ExternalChargePort.ChargeOrder;
import ai.motoria.common.port.ExternalChargePort.RefundOrder;
import ai.motoria.omniabrain.service.OmniaBrainSettings;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Generic JSON adapter (design D7). Base URL, paths, header names and response fields are configuration, so it can be
 * mapped to OmniaBrain's API once its documentation arrives (gate 0.1) without code changes where possible. Every request
 * is signed (HMAC-SHA256 over {@code timestamp.body}) and carries the idempotency key. Never logs bodies.
 */
@ApplicationScoped
public class HttpOmniaBrainTransport implements OmniaBrainTransport {

    @Inject
    OmniaBrainSettings settings;

    @Inject
    ObjectMapper mapper;

    /** Sends one request; replaceable in tests. */
    interface Sender {
        Response send(URI uri, Map<String, String> headers, byte[] body) throws IOException, InterruptedException;
    }

    record Response(int status, String body) {
    }

    private volatile Sender sender;

    @Override
    public String name() {
        return OmniaBrainSettings.HTTP;
    }

    @Override
    public Delivery deliver(OutboundMessage message) {
        String path = pathFor(message.type());
        Response response = post(path, message.idempotencyKey(), Envelopes.outbound(mapper, message));
        if (response.status() == 409) {
            // Already registered under this idempotency key: sent, waiting for the confirmation like any other.
            return new Delivery(null, false);
        }
        failIfNotSuccess(response);
        JsonNode node = readOrEmpty(response.body());
        return new Delivery(text(node, settings.fieldChargeId()), node.path(settings.fieldConfirmed()).asBoolean(false));
    }

    @Override
    public ChargeLink requestCharge(ChargeOrder order, OmniaBrainPort.Customer customer) {
        ObjectNode body = mapper.createObjectNode();
        body.put("reference", order.chargeId().toString());
        body.put("service", order.purpose() == null ? null : order.purpose().name());
        body.put("amount", order.amount().toPlainString());
        body.put("currency", order.currency());
        body.put("description", order.description());
        body.put("returnUrl", order.returnUrl());
        ObjectNode customerNode = body.putObject("customer");
        customerNode.put("reference", customer.userId() == null ? null : customer.userId().toString());
        customerNode.put("name", customer.name());
        customerNode.put("email", customer.email());
        customerNode.put("fiscalId", customer.fiscalId());
        Response response = post(settings.pathCharges(), "charge:" + order.chargeId(), bytes(body));
        failIfNotSuccess(response);
        JsonNode node = readOrEmpty(response.body());
        String id = text(node, settings.fieldChargeId());
        String url = text(node, settings.fieldPaymentUrl());
        if (id == null || url == null || !url.startsWith("https://")) {
            throw new TransportException("The charge answer has no id or https payment link", true);
        }
        return new ChargeLink(id, url);
    }

    @Override
    public boolean refund(RefundOrder order) {
        if (order.externalChargeId() == null) {
            return false;
        }
        ObjectNode body = mapper.createObjectNode();
        body.put("reference", order.chargeId().toString());
        body.put("amount", order.amount().toPlainString());
        body.put("currency", order.currency());
        String path = settings.pathRefunds().replace("{externalChargeId}",
                java.net.URLEncoder.encode(order.externalChargeId(), StandardCharsets.UTF_8));
        try {
            Response response = post(path, "refund:" + order.chargeId(), bytes(body));
            return response.status() == 409 || (response.status() >= 200 && response.status() < 300);
        } catch (TransportException exception) {
            Log.warnv("omniabrain.http.refund.failed charge={0} error={1}", order.chargeId(), exception.getMessage());
            return false;
        }
    }

    static String pathFor(String type, OmniaBrainSettings settings) {
        if (type.startsWith("customer.")) {
            return settings.pathCustomers();
        }
        if (type.startsWith("usage.")) {
            return settings.pathUsage();
        }
        if (type.startsWith("attribution.")) {
            return settings.pathAttribution();
        }
        if (type.startsWith("ticket.")) {
            return settings.pathTickets();
        }
        if (type.startsWith("settlement.")) {
            return settings.pathSettlements();
        }
        if (type.startsWith("insurance.quote.")) {
            return settings.pathInsuranceQuotes();
        }
        throw new TransportException("No path for event type " + type, true);
    }

    private String pathFor(String type) {
        return pathFor(type, settings);
    }

    private Response post(String path, String idempotencyKey, byte[] body) {
        String base = settings.httpBaseUrl()
                .orElseThrow(() -> new TransportException("motoria.omniabrain.http.base-url is not configured", false));
        String secret = settings.outboundSecret()
                .orElseThrow(() -> new TransportException("motoria.omniabrain.outbound-secret is not configured", false));
        long timestamp = Instant.now().getEpochSecond();
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put(settings.timestampHeader(), Long.toString(timestamp));
        headers.put(settings.signatureHeader(), OmniaBrainSignature.sign(secret, timestamp, body));
        headers.put(settings.idempotencyHeader(), idempotencyKey);
        settings.apiKey().ifPresent(key -> headers.put(settings.apiKeyHeader(), settings.apiKeyPrefix() + key));
        try {
            Response response = sender().send(URI.create(base + (path.startsWith("/") ? path : "/" + path)), headers, body);
            Log.debugv("omniabrain.http.sent path={0} status={1}", path, response.status());
            return response;
        } catch (IOException exception) {
            throw new TransportException("I/O error: " + exception.getClass().getSimpleName(), false);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new TransportException("Interrupted", false);
        } catch (IllegalArgumentException exception) {
            throw new TransportException("Invalid OmniaBrain URL", true);
        }
    }

    private static void failIfNotSuccess(Response response) {
        int status = response.status();
        if (status >= 200 && status < 300) {
            return;
        }
        boolean retryable = status == 408 || status == 425 || status == 429 || status >= 500;
        throw new TransportException("HTTP " + status, !retryable);
    }

    private JsonNode readOrEmpty(String body) {
        if (body == null || body.isBlank()) {
            return mapper.createObjectNode();
        }
        try {
            return mapper.readTree(body);
        } catch (IOException exception) {
            return mapper.createObjectNode();
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }

    private byte[] bytes(ObjectNode node) {
        try {
            return mapper.writeValueAsBytes(node);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    void useSender(Sender replacement) {
        this.sender = replacement;
    }

    private Sender sender() {
        if (sender == null) {
            synchronized (this) {
                if (sender == null) {
                    HttpClient client = HttpClient.newBuilder().connectTimeout(settings.httpTimeout()).build();
                    sender = (uri, headers, body) -> {
                        HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(settings.httpTimeout())
                                .POST(HttpRequest.BodyPublishers.ofByteArray(body));
                        headers.forEach(request::header);
                        HttpResponse<String> response = client.send(request.build(),
                                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                        return new Response(response.statusCode(), response.body());
                    };
                }
            }
        }
        return sender;
    }

}
