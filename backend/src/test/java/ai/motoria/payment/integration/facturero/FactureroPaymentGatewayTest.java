package ai.motoria.payment.integration.facturero;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.integration.PaymentGateway.EventType;
import ai.motoria.payment.integration.PaymentGateway.GatewayEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** add-pagos-facturero: the provider against a local fake of Facturero's API (no external host is called). */
class FactureroPaymentGatewayTest {

    private static final UUID CHARGE = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e");
    private static final UUID PAYER = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
    private static final String PAY_PAGE = "11111111-1111-4111-8111-111111111111";
    private static final String CLAVE = "5".repeat(50);
    private static final String REF = CLAVE + ":" + PAY_PAGE;
    private static final String SECRET = "test-".repeat(6);
    private static final Instant NOW = Instant.parse("2026-12-29T18:00:00Z");
    private static final BigDecimal FEE = new BigDecimal("7570.00");
    private static final String RECEIPT = "/v1/comprobantes/" + CLAVE;
    private static final String STATUS = "/v1/pay/" + PAY_PAGE + "/status";

    private final ObjectMapper mapper = new ObjectMapper();
    private final UserContactPort contacts = mock(UserContactPort.class);
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final Map<String, String> bodies = new ConcurrentHashMap<>();
    private final Map<String, String> keys = new ConcurrentHashMap<>();
    private final Map<String, String> answers = new ConcurrentHashMap<>();
    private final Map<String, Integer> statuses = new ConcurrentHashMap<>();
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            calls.add(exchange.getRequestMethod() + " " + path);
            bodies.put(path, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String key = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            keys.put(path, key == null ? "" : key);
            byte[] answer = answers.getOrDefault(path, "{}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(statuses.getOrDefault(path, 200), answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        when(contacts.findContact(PAYER)).thenReturn(Optional.of(
                new UserContactSnapshot(PAYER, "Ana Prueba", null, "ana@example.com")));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private FactureroSettings settings(String key, String url) {
        return new FactureroSettings(url, key, SECRET, "8361000000000", EnumSet.of(ChargePurpose.PROMOTION), List.of(),
                List.of(), Duration.ofSeconds(5));
    }

    private FactureroPaymentGateway gateway(String key) {
        return new FactureroPaymentGateway(settings(key, "http://127.0.0.1:" + server.getAddress().getPort()), mapper,
                contacts, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static PaymentGateway.CheckoutRequest request(ChargePurpose purpose, String currency) {
        return new PaymentGateway.CheckoutRequest(CHARGE, FEE, currency, "Destacado 15 días",
                "https://motoria.example/payments/" + CHARGE, purpose, PAYER, NOW.plusSeconds(1800));
    }

    private static String receipt(String total, String payment, String environment, boolean livemode, String status) {
        return """
                {"clave":"%s","payToken":"%s","saleRef":"%s","totalVoucher":%s,"currency":"CRC","livemode":%s,
                 "paymentStatus":%s,"paymentEnvironment":"%s","status":"%s"}"""
                .formatted(CLAVE, PAY_PAGE, CHARGE, total, livemode, payment == null ? "null" : '"' + payment + '"',
                        environment, status);
    }

    private static byte[] event(String type, boolean livemode, String environment, String invoiceStatus) {
        return """
                {"id":"evt_1","type":"%s","createdAt":"2026-12-29T18:00:00Z","livemode":%s,"data":{"saleRef":"%s",
                 "clave":"%s","amount":"7570.00","currency":"CRC","paymentStatus":"PAID","paymentEnvironment":"%s",
                 "invoiceStatus":"%s"}}""".formatted(type, livemode, CHARGE, CLAVE, environment, invoiceStatus)
                .getBytes(StandardCharsets.UTF_8);
    }

    private static Map<String, String> signed(byte[] body, Instant at) {
        String time = String.valueOf(at.getEpochSecond());
        return Map.of("x-facturero-signature", "t=" + time + ",v1=" + FactureroPaymentGateway.sign(SECRET, time, body));
    }

    @Test
    void theCheckoutIsATicketForExactlyTheFeeWithVatIncluded() throws IOException {
        answers.put("/v1/comprobantes", receipt("7570.00000", null, "", false, "BORRADOR"));

        PaymentGateway.Checkout checkout = gateway("test_x").createCheckout(request(ChargePurpose.PROMOTION, "CRC"));

        assertEquals(REF, checkout.providerRef());
        assertTrue(checkout.url().endsWith("/v1/pay/" + PAY_PAGE));
        assertEquals(CHARGE.toString(), keys.get("/v1/comprobantes"));
        JsonNode sent = mapper.readTree(bodies.get("/v1/comprobantes"));
        assertEquals("CHECKOUT", sent.path("modality").asText());
        assertEquals("04", sent.path("docType").asText());
        assertEquals(CHARGE.toString(), sent.path("saleRef").asText());
        assertEquals("2026-12-29T18:30:00Z", sent.path("expiresAt").asText());
        assertEquals("ana@example.com", sent.path("receiver").path("email").asText());
        assertEquals("6699.11504", sent.path("lines").path(0).path("unitPrice").asText());
    }

    @Test
    void aCheckoutForAnotherAmountOrEnvironmentIsRefused() {
        answers.put("/v1/comprobantes", receipt("8554.10", null, "", false, "BORRADOR"));
        assertThrows(IllegalStateException.class,
                () -> gateway("test_x").createCheckout(request(ChargePurpose.PROMOTION, "CRC")));
        answers.put("/v1/comprobantes", receipt("7570.00", null, "", false, "BORRADOR"));
        assertThrows(IllegalStateException.class,
                () -> gateway("fk_x").createCheckout(request(ChargePurpose.PROMOTION, "CRC")));
    }

    @Test
    void moneyOfThirdPartiesAndDollarsAreNeverSent() {
        assertThrows(IllegalArgumentException.class,
                () -> gateway("test_x").createCheckout(request(ChargePurpose.PARTS_ORDER, "CRC")));
        assertThrows(IllegalArgumentException.class,
                () -> gateway("test_x").createCheckout(request(ChargePurpose.PROMOTION, "USD")));
        assertTrue(calls.isEmpty());
    }

    @Test
    void aSignedPaymentIsReadWithItsAmountAndItsAcceptedReceipt() {
        byte[] body = event("payment.paid", true, "PROD", "ACEPTADO");
        GatewayEvent event = gateway("fk_x").parseWebhook(signed(body, NOW), body);

        assertEquals(EventType.PAID, event.type());
        assertEquals("paid:" + CLAVE, event.eventId());
        assertEquals(CHARGE, event.chargeId());
        assertEquals(FEE, event.amount());
        assertEquals("CRC", event.currency());
        assertEquals(CLAVE, event.invoiceKey());
        assertNull(event.providerRef(), "the checkout reference is kept: refunds need it");
    }

    @Test
    void aSandboxPaymentNeverPaysARealService() {
        byte[] sandbox = event("payment.paid", true, "SANDBOX", "ENVIADO");
        assertEquals(EventType.NOTICE, gateway("fk_x").parseWebhook(signed(sandbox, NOW), sandbox).type());
        byte[] test = event("payment.paid", false, "SANDBOX", "ENVIADO");
        assertEquals(EventType.NOTICE, gateway("fk_x").parseWebhook(signed(test, NOW), test).type());
        assertEquals(EventType.PAID, gateway("test_x").parseWebhook(signed(test, NOW), test).type());
    }

    @Test
    void anAlteredOldOrUnsignedMessageIsRefused() {
        byte[] body = event("payment.paid", false, "SANDBOX", "ENVIADO");
        byte[] altered = event("payment.paid", false, "SANDBOX", "ACEPTADO");
        FactureroPaymentGateway gateway = gateway("test_x");
        assertThrows(PaymentGateway.InvalidSignatureException.class,
                () -> gateway.parseWebhook(signed(body, NOW), altered));
        assertThrows(PaymentGateway.InvalidSignatureException.class,
                () -> gateway.parseWebhook(signed(body, NOW.minusSeconds(301)), body));
        assertThrows(PaymentGateway.InvalidSignatureException.class, () -> gateway.parseWebhook(Map.of(), body));
    }

    @Test
    void otherMessagesAreOnlyNotices() {
        byte[] declined = event("payment.declined", false, "SANDBOX", "BORRADOR");
        GatewayEvent notice = gateway("test_x").parseWebhook(signed(declined, NOW), declined);
        assertEquals(EventType.NOTICE, notice.type());
        assertNull(notice.invoiceKey());
        byte[] accepted = event("invoice.accepted", false, "SANDBOX", "ACEPTADO");
        assertEquals(CLAVE, gateway("test_x").parseWebhook(signed(accepted, NOW), accepted).invoiceKey());
        byte[] ping = """
                {"id":"evt_2","type":"ping","data":{"message":"x"}}""".getBytes(StandardCharsets.UTF_8);
        assertNull(gateway("test_x").parseWebhook(signed(ping, NOW), ping).chargeId());
    }

    @Test
    void theLookupFindsThePaymentWithTheSameEventId() {
        PaymentGateway.LookupRequest lookup = new PaymentGateway.LookupRequest(CHARGE, REF, FEE, "CRC", NOW);
        answers.put(RECEIPT, receipt("7570.00", null, "", false, "BORRADOR"));
        assertTrue(gateway("test_x").lookup(lookup).isEmpty());
        assertTrue(calls.contains("GET " + STATUS), "Facturero is made to ask CyberSource");

        answers.put(RECEIPT, receipt("7570.00", "PAID", "SANDBOX", false, "ENVIADO"));
        GatewayEvent event = gateway("test_x").lookup(lookup).orElseThrow();
        assertEquals("paid:" + CLAVE, event.eventId());
        assertEquals(FEE, event.amount());
    }

    @Test
    void aFailedLookupIsUnknownAndNotAnUnpaidCharge() {
        answers.put(RECEIPT, receipt("7570.00", null, "", false, "BORRADOR"));
        statuses.put(STATUS, 502);
        assertThrows(IllegalStateException.class, () -> gateway("test_x")
                .lookup(new PaymentGateway.LookupRequest(CHARGE, REF, FEE, "CRC", NOW)));

        // Facturero answers 200 when it could not ask CyberSource.
        statuses.put(STATUS, 200);
        answers.put(STATUS, """
                {"verified":false}""");
        assertThrows(IllegalStateException.class, () -> gateway("test_x")
                .lookup(new PaymentGateway.LookupRequest(CHARGE, REF, FEE, "CRC", NOW)));
    }

    @Test
    void aRefundCarriesItsOwnKeyAndIsNotAcceptedWhenUncertain() {
        PaymentGateway.RefundRequest refund = new PaymentGateway.RefundRequest(CHARGE, REF, FEE, "CRC", FEE,
                BigDecimal.ZERO, 1);
        assertTrue(gateway("test_x").refund(refund).accepted());
        assertEquals(CHARGE + "-r1", keys.get(RECEIPT + "/refund"));

        statuses.put(RECEIPT + "/refund", 409);
        answers.put(RECEIPT + "/refund", """
                {"code":"REFUND_UNCERTAIN"}""");
        answers.put(RECEIPT, receipt("7570.00", "PAID", "SANDBOX", false, "ACEPTADO"));
        PaymentGateway.RefundResult uncertain = gateway("test_x").refund(refund);
        assertFalse(uncertain.accepted());
        assertTrue(uncertain.detail().contains("REFUND_UNCERTAIN"));

        answers.put(RECEIPT, receipt("7570.00", "REFUNDED", "SANDBOX", false, "ACEPTADO"));
        assertTrue(gateway("test_x").refund(refund).accepted(), "a person already gave everything back");
    }

    @Test
    void theConfigurationIsCheckedWithoutShowingSecrets() {
        assertTrue(settings("test_x", "https://facturero.example").problems().isEmpty());
        FactureroSettings wrong = new FactureroSettings("http://x", "secret-key", "short", "123",
                EnumSet.noneOf(ChargePurpose.class), List.of("PARTS_ORDER"), List.of("motoria.promotion.currency"),
                Duration.ofSeconds(5));
        assertEquals(6, wrong.problems().size());
        assertFalse(wrong.problems().toString().contains("secret-key"));
    }
}
