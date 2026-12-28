package ai.motoria.omniabrain.integration;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.ExternalChargePort;
import ai.motoria.omniabrain.TestFields;
import ai.motoria.omniabrain.service.TestSettings;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-integracion-omniabrain D7: generic signed JSON, configurable paths, retryable versus permanent errors. */
class HttpOmniaBrainTransportTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private HttpOmniaBrainTransport transport;
    private final List<Request> requests = new ArrayList<>();
    private HttpOmniaBrainTransport.Response next;

    record Request(URI uri, Map<String, String> headers, byte[] body) {
    }

    @BeforeEach
    void setUp() {
        transport = new HttpOmniaBrainTransport();
        TestFields.set(transport, "settings", TestSettings.of(true, "http"));
        TestFields.set(transport, "mapper", mapper);
        transport.useSender((uri, headers, body) -> {
            requests.add(new Request(uri, headers, body));
            return next;
        });
    }

    private static OmniaBrainTransport.OutboundMessage message(String type) {
        return new OmniaBrainTransport.OutboundMessage(UUID.randomUUID(), type, 1, "usage:FEATURED:p1",
                Instant.parse("2026-12-20T12:00:00Z"), "{\"kind\":\"FEATURED\"}");
    }

    @Test
    void eventsAreSignedWithIdempotencyKeyAndRoutedByFamily() throws Exception {
        next = new HttpOmniaBrainTransport.Response(202, "{\"id\":\"OB-1\",\"confirmed\":true}");
        OmniaBrainTransport.Delivery delivery = transport.deliver(message("usage.reported"));
        assertEquals("OB-1", delivery.externalRef());
        assertTrue(delivery.confirmed());
        Request request = requests.get(0);
        assertEquals(URI.create("https://omniabrain.test/api/usage-events"), request.uri());
        assertEquals("usage:FEATURED:p1", request.headers().get("Idempotency-Key"));
        String ts = request.headers().get("X-OmniaBrain-Timestamp");
        assertDoesNotThrow(() -> OmniaBrainSignature.verify(TestSettings.OUTBOUND_SECRET,
                request.headers().get("X-OmniaBrain-Signature"), ts, request.body(), Instant.now(),
                Duration.ofMinutes(5)));
        JsonNode envelope = mapper.readTree(request.body());
        assertEquals("usage.reported", envelope.get("type").asText());
        assertEquals("FEATURED", envelope.get("data").get("kind").asText());
        assertEquals(1, envelope.get("version").asInt());

        transport.deliver(message("ticket.opened"));
        assertEquals("/api/tickets", requests.get(1).uri().getPath());
    }

    @Test
    void serverErrorsAreRetriedAndContentErrorsAreNot() {
        next = new HttpOmniaBrainTransport.Response(503, "");
        assertFalse(assertThrows(OmniaBrainTransport.TransportException.class,
                () -> transport.deliver(message("usage.reported"))).permanent());
        next = new HttpOmniaBrainTransport.Response(429, "");
        assertFalse(assertThrows(OmniaBrainTransport.TransportException.class,
                () -> transport.deliver(message("usage.reported"))).permanent());
        next = new HttpOmniaBrainTransport.Response(400, "");
        assertTrue(assertThrows(OmniaBrainTransport.TransportException.class,
                () -> transport.deliver(message("usage.reported"))).permanent());
        // 409: already registered under that key
        next = new HttpOmniaBrainTransport.Response(409, "");
        assertFalse(transport.deliver(message("usage.reported")).confirmed());
    }

    @Test
    void chargeReturnsTheHttpsPaymentLink() {
        UUID chargeId = UUID.randomUUID();
        ExternalChargePort.ChargeOrder order = new ExternalChargePort.ChargeOrder(chargeId, ChargePurpose.PROMOTION,
                UUID.randomUUID(), new BigDecimal("5000.00"), "CRC", "Destacado", "https://app/payments/x");
        next = new HttpOmniaBrainTransport.Response(201, "{\"id\":\"OB-CH-1\",\"paymentUrl\":\"https://pay.test/1\"}");
        ExternalChargePort.ChargeLink link = transport.requestCharge(order,
                new OmniaBrainPort.Customer(order.payerId(), "Ana", "ana@example.test", null));
        assertEquals("OB-CH-1", link.externalChargeId());
        assertEquals("https://pay.test/1", link.paymentUrl());
        assertEquals("charge:" + chargeId, requests.get(0).headers().get("Idempotency-Key"));

        next = new HttpOmniaBrainTransport.Response(201, "{\"id\":\"OB-CH-2\",\"paymentUrl\":\"http://pay.test/1\"}");
        assertThrows(OmniaBrainTransport.TransportException.class, () -> transport.requestCharge(order,
                new OmniaBrainPort.Customer(order.payerId(), null, null, null)));
    }

    @Test
    void refundUsesTheExternalChargeInThePath() {
        next = new HttpOmniaBrainTransport.Response(200, "{}");
        assertTrue(transport.refund(new ExternalChargePort.RefundOrder(UUID.randomUUID(), "OB-CH-1", BigDecimal.TEN,
                "CRC")));
        assertEquals("/api/charges/OB-CH-1/refunds", requests.get(0).uri().getPath());
        next = new HttpOmniaBrainTransport.Response(500, "");
        assertFalse(transport.refund(new ExternalChargePort.RefundOrder(UUID.randomUUID(), "OB-CH-1", BigDecimal.TEN,
                "CRC")));
    }
}
