package ai.motoria.payment.integration.cybersource;

import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.integration.PaymentGateway.EventType;
import ai.motoria.payment.integration.PaymentGateway.GatewayEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static ai.motoria.payment.integration.cybersource.CybersourceFixtures.CHARGE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-pagos-cybersource: the provider end to end against a local fake of the REST API (no external host is called):
 * checkout fields, verified notifications and their mapping, reconciliation and idempotent refunds.
 */
class CybersourcePaymentGatewayTest {

    private static final UUID CHARGE_ID = UUID.fromString(CHARGE);
    private static final String TXN = "7417111702443232235535";

    private HttpServer server;
    private String base;
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final Map<String, String> authorization = new ConcurrentHashMap<>();
    private final Map<String, String> responses = new ConcurrentHashMap<>();
    private final Map<String, Integer> statuses = new ConcurrentHashMap<>();
    private final Map<String, String> searches = new ConcurrentHashMap<>();
    private final Map<String, Map<String, String>> requestHeaders = new ConcurrentHashMap<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String path = exchange.getRequestURI().getPath();
            calls.add(exchange.getRequestMethod() + " " + path + " " + body);
            Map<String, String> headers = new LinkedHashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(), values.get(0)));
            requestHeaders.put(path, headers);
            authorization.put(path, headers.getOrDefault("authorization", ""));
            String answer = responses.getOrDefault(path, "{}");
            if (path.equals("/tss/v2/searches")) {
                // A search may be answered by the code it asks for (the charge, or one of its refunds).
                for (Map.Entry<String, String> byCode : searches.entrySet()) {
                    if (body.contains("clientReferenceInformation.code:" + byCode.getKey() + " AND")) {
                        answer = byCode.getValue();
                    }
                }
            }
            byte[] response = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(statuses.getOrDefault(path, 201), response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private CybersourcePaymentGateway gateway(String restAuth) {
        CybersourceSettings settings = CybersourceFixtures.settings(base, restAuth);
        Clock clock = Clock.fixed(Instant.parse("2026-12-22T15:16:54.789Z"), ZoneOffset.UTC);
        return new CybersourcePaymentGateway(settings, new CybersourceRestClient(HttpClient.newHttpClient(),
                new ObjectMapper(), settings, clock), "https://motoria.example", clock);
    }

    // ---------- checkout ----------

    @Test
    void checkoutUsesTheProfileOfTheCurrencyAndThePortalPage() {
        PaymentGateway.Checkout checkout = gateway("jwt").createCheckout(new PaymentGateway.CheckoutRequest(CHARGE_ID,
                new BigDecimal("15000"), "CRC", "Inspección", "ignored"));
        assertEquals("crc:" + CHARGE, checkout.providerRef());
        assertEquals("https://motoria.example/payments/" + CHARGE, checkout.url());
        assertEquals("usd:" + CHARGE, gateway("jwt").createCheckout(new PaymentGateway.CheckoutRequest(CHARGE_ID,
                new BigDecimal("25.50"), "USD", "x", "ignored")).providerRef());
    }

    @Test
    void checkoutRefusesCurrenciesWithoutProfileAndAmountsWithMoreThanTwoDecimals() {
        CybersourcePaymentGateway gateway = gateway("jwt");
        assertThrows(IllegalStateException.class, () -> gateway.createCheckout(new PaymentGateway.CheckoutRequest(
                CHARGE_ID, BigDecimal.TEN, "EUR", "x", "r")));
        assertThrows(IllegalArgumentException.class, () -> gateway.createCheckout(new PaymentGateway.CheckoutRequest(
                CHARGE_ID, new BigDecimal("10.005"), "USD", "x", "r")));
    }

    @Test
    void hostedFormIsSignedFreshForEachAttemptAndCarriesNoCardField() {
        CybersourcePaymentGateway gateway = gateway("jwt");
        PaymentGateway.HostedFormRequest request = new PaymentGateway.HostedFormRequest(CHARGE_ID,
                new BigDecimal("15000"), "CRC", "crc:" + CHARGE, "es");
        PaymentGateway.HostedForm first = gateway.hostedForm(request).orElseThrow();
        PaymentGateway.HostedForm second = gateway.hostedForm(request).orElseThrow();
        Map<String, String> fields = first.fields();
        assertEquals("https://testsecureacceptance.cybersource.com/pay", first.action());
        assertEquals("sale", fields.get("transaction_type"));
        assertEquals("15000.00", fields.get("amount"));
        assertEquals("CRC", fields.get("currency"));
        assertEquals(CHARGE, fields.get("reference_number"));
        assertEquals("es-mx", fields.get("locale"));
        assertEquals("2026-12-22T15:16:54Z", fields.get("signed_date_time"));
        assertEquals(CybersourceFixtures.ACCESS_KEY, fields.get("access_key"));
        assertEquals(CybersourceFixtures.PROFILE_ID, fields.get("profile_id"));
        assertEquals("https://motoria.example/api/payments/returns/cybersource",
                fields.get("override_custom_receipt_page"));
        assertEquals("https://motoria.example/api/payments/webhooks/cybersource",
                fields.get("override_backoffice_post_url"));
        assertTrue(fields.get("signed_field_names").endsWith(",signed_field_names"));
        for (String name : fields.keySet()) {
            assertFalse(name.startsWith("card_"), name);
            if (!"signature".equals(name)) {
                assertTrue(("," + fields.get("signed_field_names") + ",").contains("," + name + ","), name);
            }
        }
        assertTrue(SecureAcceptanceSignature.verify(fields, CybersourceFixtures.SECRET));
        assertNotEquals(fields.get("transaction_uuid"), second.fields().get("transaction_uuid"));
        assertEquals(32, fields.get("transaction_uuid").length());
        assertEquals("en-us", gateway.hostedForm(new PaymentGateway.HostedFormRequest(CHARGE_ID,
                new BigDecimal("15000"), "CRC", "crc:" + CHARGE, "en")).orElseThrow().fields().get("locale"));
    }

    @Test
    void hostedFormRefusesAReferenceOfAnotherCharge() {
        assertThrows(IllegalStateException.class, () -> gateway("jwt").hostedForm(new PaymentGateway.HostedFormRequest(
                UUID.randomUUID(), BigDecimal.TEN, "CRC", "crc:" + CHARGE, "es")));
    }

    // ---------- notifications ----------

    @Test
    void acceptedNotificationIsAPaymentWithTheTransactionAsReference() {
        GatewayEvent event = gateway("jwt").parseWebhook(Map.of(), body(SecureAcceptanceSignatureTest.acceptBody()));
        assertEquals(EventType.PAID, event.type());
        assertEquals("txn:" + TXN, event.eventId());
        assertEquals(CHARGE_ID, event.chargeId());
        assertEquals("crc:" + CHARGE + ":" + TXN, event.providerRef());
        assertEquals(0, new BigDecimal("15000").compareTo(event.amount()));
        assertEquals("CRC", event.currency());
    }

    @Test
    void theSameNotificationTwiceHasTheSameEventId() {
        CybersourcePaymentGateway gateway = gateway("jwt");
        byte[] body = body(SecureAcceptanceSignatureTest.acceptBody());
        assertEquals(gateway.parseWebhook(Map.of(), body).eventId(), gateway.parseWebhook(Map.of(), body).eventId());
    }

    @Test
    void invalidOrAlteredNotificationsAreRejected() {
        CybersourcePaymentGateway gateway = gateway("jwt");
        String valid = SecureAcceptanceSignatureTest.acceptBody();
        assertThrows(PaymentGateway.InvalidSignatureException.class,
                () -> gateway.parseWebhook(Map.of(), body(valid.replace("auth_amount=15000.00", "auth_amount=1.00"))));
        assertThrows(PaymentGateway.InvalidSignatureException.class,
                () -> gateway.parseWebhook(Map.of(), body(valid.replaceAll("signature=[^&]*", "signature=AAAA"))));
        assertThrows(PaymentGateway.InvalidSignatureException.class,
                () -> gateway.parseWebhook(Map.of(), body(valid + "&decision=ACCEPT")));
        assertThrows(PaymentGateway.InvalidSignatureException.class,
                () -> gateway.parseWebhook(Map.of(), body("not a form")));
    }

    @Test
    void otherDecisionsAreRecordedButDoNotChangeTheCharge() {
        CybersourcePaymentGateway gateway = gateway("jwt");
        for (String decision : List.of("DECLINE", "REVIEW", "ERROR", "CANCEL")) {
            GatewayEvent event = gateway.parseWebhook(Map.of(), body(signed(decision, "481", CybersourceFixtures.SECRET,
                    CybersourceFixtures.ACCESS_KEY, "15000.00")));
            assertEquals(EventType.NOTICE, event.type(), decision);
            assertEquals("sa:" + decision.toLowerCase() + ":" + TXN, event.eventId());
            assertNull(event.providerRef());
        }
        assertEquals(PaymentGateway.ReturnOutcome.APPROVED, CybersourceDecision.ACCEPT.outcome());
        assertEquals(PaymentGateway.ReturnOutcome.DECLINED, CybersourceDecision.DECLINE.outcome());
        assertEquals(PaymentGateway.ReturnOutcome.REVIEW, CybersourceDecision.REVIEW.outcome());
        assertEquals(PaymentGateway.ReturnOutcome.ERROR, CybersourceDecision.ERROR.outcome());
        assertEquals(PaymentGateway.ReturnOutcome.CANCELLED, CybersourceDecision.CANCEL.outcome());
        assertTrue(CybersourceDecision.of("PARTIAL").isEmpty());
        assertThrows(PaymentGateway.InvalidSignatureException.class, () -> gateway.parseWebhook(Map.of(),
                body(signed("SOMETHING_NEW", "100", CybersourceFixtures.SECRET, CybersourceFixtures.ACCESS_KEY,
                        "15000.00"))));
    }

    @Test
    void partialApprovalReportsTheAuthorizedAmount() {
        Map<String, String> fields = responseFields("ACCEPT", "110", CybersourceFixtures.ACCESS_KEY, "15000.00");
        fields.put("auth_amount", "9000.00");
        GatewayEvent event = gateway("jwt").parseWebhook(Map.of(),
                body(SecureAcceptanceResponseTestAccess.signedBody(fields, CybersourceFixtures.SECRET)));
        assertEquals(0, new BigDecimal("9000").compareTo(event.amount()));
    }

    @Test
    void anAcceptanceWithoutASignedAuthorizedAmountIsRefused() {
        Map<String, String> fields = responseFields("ACCEPT", "100", CybersourceFixtures.ACCESS_KEY, "15000.00");
        fields.remove("auth_amount");
        assertThrows(PaymentGateway.InvalidSignatureException.class, () -> gateway("jwt").parseWebhook(Map.of(),
                body(SecureAcceptanceResponseTestAccess.signedBody(fields, CybersourceFixtures.SECRET))),
                "the amount requested is not the amount approved");
        fields.put("auth_amount", "not-a-number");
        assertThrows(PaymentGateway.InvalidSignatureException.class, () -> gateway("jwt").parseWebhook(Map.of(),
                body(SecureAcceptanceResponseTestAccess.signedBody(fields, CybersourceFixtures.SECRET))));
    }

    @Test
    void aResponseSignedWithTheKeyBeingRotatedOutStillVerifies() {
        GatewayEvent event = gateway("jwt").parseWebhook(Map.of(), body(signed("ACCEPT", "100",
                CybersourceFixtures.OLD_SECRET, CybersourceFixtures.OLD_ACCESS_KEY, "15000.00")));
        assertEquals(EventType.PAID, event.type());
        // The old secret with the current access key does not verify.
        assertThrows(PaymentGateway.InvalidSignatureException.class, () -> gateway("jwt").parseWebhook(Map.of(),
                body(signed("ACCEPT", "100", CybersourceFixtures.OLD_SECRET, CybersourceFixtures.ACCESS_KEY,
                        "15000.00"))));
    }

    @Test
    void browserReturnOnlyChoosesThePage() {
        CybersourcePaymentGateway gateway = gateway("jwt");
        assertEquals(PaymentGateway.ReturnOutcome.CANCELLED, gateway.parseBrowserReturn(Map.of(), body(signed("CANCEL",
                "200", CybersourceFixtures.SECRET, CybersourceFixtures.ACCESS_KEY, "15000.00"))).orElseThrow().outcome());
        assertTrue(gateway.parseBrowserReturn(Map.of(), body(SecureAcceptanceSignatureTest.acceptBody()
                .replace("decision=ACCEPT", "decision=DECLINE"))).isEmpty());
        assertTrue(calls.isEmpty());
    }

    // ---------- reconciliation ----------

    @Test
    void lookupFindsASettledSaleWithTheSameEventIdAsItsNotification() {
        responses.put("/tss/v2/searches", search(app("ics_auth", "SOK"), app("ics_bill", "SOK")));
        Optional<GatewayEvent> event = gateway("jwt").lookup(lookup());
        assertEquals(EventType.PAID, event.orElseThrow().type());
        assertEquals("txn:" + TXN, event.get().eventId());
        assertEquals("crc:" + CHARGE + ":" + TXN, event.get().providerRef());
        assertEquals(0, new BigDecimal("15000").compareTo(event.get().amount()));
        String call = calls.get(0);
        assertTrue(call.startsWith("POST /tss/v2/searches "));
        assertTrue(call.contains("clientReferenceInformation.code:" + CHARGE));
        assertTrue(authorization.get("/tss/v2/searches").startsWith("Bearer "));
    }

    @Test
    void lookupIgnoresDeclinedOrVoidedSales() {
        responses.put("/tss/v2/searches", search(app("ics_auth", "DAVSNO"), app("ics_bill", "DNOAUTH")));
        assertTrue(gateway("jwt").lookup(lookup()).isEmpty());
        responses.put("/tss/v2/searches", search(app("ics_bill", "SOK"), app("ics_void", "SOK")));
        assertTrue(gateway("jwt").lookup(lookup()).isEmpty());
        responses.put("/tss/v2/searches", "{\"_embedded\":{\"transactionSummaries\":[]}}");
        assertTrue(gateway("jwt").lookup(lookup()).isEmpty());
    }

    // ---------- refunds ----------

    private static final String REF = "crc:" + CHARGE + ":" + TXN;
    private static final BigDecimal PAID = new BigDecimal("15000");

    /** The first refund of the charge, for everything that was paid. */
    private static PaymentGateway.RefundRequest whole(String providerRef) {
        return new PaymentGateway.RefundRequest(CHARGE_ID, providerRef, PAID, "CRC", PAID, BigDecimal.ZERO, 1);
    }

    private static PaymentGateway.RefundRequest partial(String amount, String alreadyRefunded, int sequence) {
        return new PaymentGateway.RefundRequest(CHARGE_ID, REF, new BigDecimal(amount), "CRC", PAID,
                new BigDecimal(alreadyRefunded), sequence);
    }

    private long posts(String suffix) {
        return calls.stream().filter(call -> call.startsWith("POST /pts/v2/payments/" + TXN + suffix + " ")).count();
    }

    @Test
    void refundVoidsAnUnsettledSale() {
        responses.put("/tss/v2/searches", search(app("ics_bill", "SOK")));
        responses.put("/pts/v2/payments/" + TXN + "/voids", "{\"id\":\"1\",\"status\":\"VOIDED\"}");
        PaymentGateway.RefundResult result = gateway("jwt").refund(whole(REF));
        assertTrue(result.accepted());
        assertFalse(calls.stream().anyMatch(call -> call.contains("/refunds")));
    }

    @Test
    void refundFallsBackToAFollowOnRefundWithTheAmountInMajorUnits() {
        responses.put("/tss/v2/searches", search(app("ics_bill", "SOK")));
        statuses.put("/pts/v2/payments/" + TXN + "/voids", 400);
        responses.put("/pts/v2/payments/" + TXN + "/voids", "{\"status\":\"INVALID_REQUEST\"}");
        responses.put("/pts/v2/payments/" + TXN + "/refunds", "{\"id\":\"2\",\"status\":\"PENDING\"}");
        assertTrue(gateway("jwt").refund(whole(REF)).accepted());
        String refund = calls.stream().filter(call -> call.contains("/refunds")).findFirst().orElseThrow();
        assertTrue(refund.contains("\"totalAmount\":\"15000.00\""), refund);
        assertTrue(refund.contains("\"currency\":\"CRC\""), refund);
        // Each refund of the charge carries its own code: charge id and refund number.
        assertTrue(refund.contains("\"code\":\"" + CHARGE + "-r1\""), refund);
    }

    @Test
    void refundIsNotSentTwice() {
        // A credit made before the per-refund code existed (it carries the charge id) still counts for the first refund.
        responses.put("/tss/v2/searches", search(app("ics_bill", "SOK"), app("ics_credit", "SOK")));
        assertTrue(gateway("jwt").refund(whole(REF)).accepted());
        assertEquals(0, posts("/voids") + posts("/refunds"));
    }

    @Test
    void refundRejectedOrWithoutTransactionIsRetriedLater() {
        responses.put("/tss/v2/searches", search(app("ics_bill", "SOK")));
        statuses.put("/pts/v2/payments/" + TXN + "/voids", 400);
        statuses.put("/pts/v2/payments/" + TXN + "/refunds", 400);
        assertFalse(gateway("jwt").refund(whole(REF)).accepted());
        assertFalse(gateway("jwt").refund(whole("crc:" + CHARGE)).accepted());
        assertFalse(gateway("jwt").refund(whole("other:" + CHARGE + ":" + TXN)).accepted());
    }

    @Test
    void whenTheSearchFailsNoMoneyIsSent() {
        statuses.put("/tss/v2/searches", 500);
        assertThrows(IllegalStateException.class, () -> gateway("jwt").refund(whole(REF)));
        assertEquals(1, calls.size());
    }

    // ---------- partial refunds (audit #1) ----------

    @Test
    void aSecondPartialRefundIsSentEvenThoughAnEarlierOneWasCredited() {
        // The charge already has the credit of its first partial refund (10000 of 15000).
        searches.put(CHARGE, searchOf(summary(TXN, CHARGE, app("ics_bill", "SOK")),
                summary("8000000000000000000001", CHARGE + "-r1", app("ics_credit", "SOK"))));
        searches.put(CHARGE + "-r2", searchOf());
        responses.put("/pts/v2/payments/" + TXN + "/refunds", "{\"id\":\"3\",\"status\":\"PENDING\"}");

        PaymentGateway.RefundResult result = gateway("jwt").refund(partial("5000", "10000", 2));

        assertTrue(result.accepted());
        assertEquals("refund pending", result.detail(), "the money was really asked back, not assumed returned");
        String refund = calls.stream().filter(call -> call.contains("/refunds")).findFirst().orElseThrow();
        assertTrue(refund.contains("\"totalAmount\":\"5000.00\""), refund);
        assertTrue(refund.contains("\"code\":\"" + CHARGE + "-r2\""), refund);
    }

    @Test
    void anEarlierCreditWithTheOldChargeCodeDoesNotHideALaterPartialRefund() {
        // Refunds made before the per-refund code carried the charge id: it only vouches for the first refund.
        responses.put("/tss/v2/searches", search(app("ics_bill", "SOK"), app("ics_credit", "SOK")));
        responses.put("/pts/v2/payments/" + TXN + "/refunds", "{\"id\":\"3\",\"status\":\"PENDING\"}");

        assertTrue(gateway("jwt").refund(partial("5000", "10000", 2)).accepted());

        assertEquals(1, posts("/refunds"));
    }

    @Test
    void theRetryOfAPartialRefundThatAlreadyWentThroughIsNotSentAgain() {
        searches.put(CHARGE + "-r2", searchOf(summary("8000000000000000000002", CHARGE + "-r2",
                app("ics_credit", "SOK"))));
        searches.put(CHARGE, searchOf(summary(TXN, CHARGE, app("ics_bill", "SOK"))));

        PaymentGateway.RefundResult result = gateway("jwt").refund(partial("5000", "10000", 2));

        assertTrue(result.accepted());
        assertEquals("already returned", result.detail());
        assertEquals(0, posts("/voids") + posts("/refunds"));
    }

    @Test
    void aPartialRefundNeverVoidsTheSale() {
        // Same day, sale not settled yet: a void would cancel the whole sale, so only the follow-on refund is sent.
        responses.put("/tss/v2/searches", search(app("ics_bill", "SOK")));
        responses.put("/pts/v2/payments/" + TXN + "/voids", "{\"id\":\"1\",\"status\":\"VOIDED\"}");
        responses.put("/pts/v2/payments/" + TXN + "/refunds", "{\"id\":\"2\",\"status\":\"PENDING\"}");

        assertTrue(gateway("jwt").refund(partial("5000", "0", 1)).accepted());

        assertEquals(0, posts("/voids"));
        assertEquals(1, posts("/refunds"));
        String refund = calls.stream().filter(call -> call.contains("/refunds")).findFirst().orElseThrow();
        assertTrue(refund.contains("\"totalAmount\":\"5000.00\""), refund);
    }

    @Test
    void theRestOfAChargeRefundedInPartIsNotVoidedEither() {
        responses.put("/tss/v2/searches", search(app("ics_bill", "SOK")));
        responses.put("/pts/v2/payments/" + TXN + "/voids", "{\"id\":\"1\",\"status\":\"VOIDED\"}");
        responses.put("/pts/v2/payments/" + TXN + "/refunds", "{\"id\":\"2\",\"status\":\"PENDING\"}");

        assertTrue(gateway("jwt").refund(partial("5000", "10000", 2)).accepted());

        assertEquals(0, posts("/voids"));
    }

    @Test
    void aSaleAlreadyVoidedNeedsNoRefund() {
        responses.put("/tss/v2/searches", search(app("ics_bill", "SOK"), app("ics_void", "SOK")));

        PaymentGateway.RefundResult result = gateway("jwt").refund(whole(REF));

        assertTrue(result.accepted());
        assertEquals(0, posts("/voids") + posts("/refunds"));
    }

    private static String summary(String id, String code, String... applications) {
        return "{\"id\":\"" + id + "\",\"clientReferenceInformation\":{\"code\":\"" + code + "\"},"
                + "\"applicationInformation\":{\"applications\":[" + String.join(",", applications) + "]},"
                + "\"orderInformation\":{\"amountDetails\":{\"totalAmount\":\"15000.00\",\"currency\":\"CRC\"}}}";
    }

    private static String searchOf(String... summaries) {
        return "{\"_embedded\":{\"transactionSummaries\":[" + String.join(",", summaries) + "]}}";
    }

    @Test
    void httpSignatureModeSendsTheSignatureHeaders() {
        responses.put("/tss/v2/searches", search(app("ics_bill", "SOK")));
        gateway("http-signature").lookup(lookup());
        Map<String, String> headers = requestHeaders.get("/tss/v2/searches");
        assertEquals("motoria_test", headers.get("v-c-merchant-id"));
        assertTrue(headers.get("digest").startsWith("SHA-256="));
        assertTrue(headers.get("signature").startsWith("keyid=\"key-123\", algorithm=\"HmacSHA256\""));
        assertFalse(headers.containsKey("authorization"));
    }

    // ---------- helpers ----------

    private static PaymentGateway.LookupRequest lookup() {
        return new PaymentGateway.LookupRequest(CHARGE_ID, "crc:" + CHARGE, new BigDecimal("15000"), "CRC",
                Instant.parse("2026-12-22T15:00:00Z"));
    }

    private static String app(String name, String rFlag) {
        return "{\"name\":\"" + name + "\",\"rFlag\":\"" + rFlag + "\",\"reasonCode\":\""
                + ("SOK".equals(rFlag) ? "100" : "202") + "\"}";
    }

    private static String search(String... applications) {
        return "{\"_embedded\":{\"transactionSummaries\":[{\"id\":\"" + TXN + "\",\"clientReferenceInformation\":"
                + "{\"code\":\"" + CHARGE + "\"},\"applicationInformation\":{\"applications\":["
                + String.join(",", applications) + "]},\"orderInformation\":{\"amountDetails\":"
                + "{\"totalAmount\":\"15000.00\",\"currency\":\"CRC\"}}}]}}";
    }

    private static Map<String, String> responseFields(String decision, String reason, String accessKey,
                                                      String amount) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("decision", decision);
        fields.put("reason_code", reason);
        fields.put("transaction_id", TXN);
        fields.put("req_reference_number", CHARGE);
        fields.put("req_amount", amount);
        if ("ACCEPT".equals(decision)) {
            fields.put("auth_amount", amount);
        }
        fields.put("req_currency", "CRC");
        fields.put("req_profile_id", CybersourceFixtures.PROFILE_ID);
        fields.put("req_access_key", accessKey);
        fields.put("req_transaction_uuid", "02815b4f08e56882751a043839b7b481");
        return fields;
    }

    private static String signed(String decision, String reason, String secret, String accessKey, String amount) {
        return SecureAcceptanceResponseTestAccess.signedBody(responseFields(decision, reason, accessKey, amount),
                secret);
    }

    private static byte[] body(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
