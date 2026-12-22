package ai.motoria.payment.rest;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.service.ChargeService;
import ai.motoria.payment.service.HostedCheckoutService;
import ai.motoria.payment.dto.CheckoutFormResponse;
import ai.motoria.payment.service.PaymentGateways;
import ai.motoria.payment.service.PaymentQueryService;
import ai.motoria.payment.service.SandboxPaymentService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-cobros-motoria: the webhook trusts only the signature; reading charges needs a session; only the ADMIN refunds.
 */
@QuarkusTest
class PaymentResourceTest {

    @InjectMock
    ChargeService chargeService;

    @InjectMock
    PaymentGateways gateways;

    @InjectMock
    PaymentQueryService queries;

    @InjectMock
    SandboxPaymentService sandbox;

    @InjectMock
    HostedCheckoutService hostedCheckout;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    private PaymentGateway gateway;

    @BeforeEach
    void setUp() {
        ValueCommands<String, Long> valueCommands = mock(ValueCommands.class);
        KeyCommands<String> keyCommands = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(valueCommands);
        when(redisDataSource.key()).thenReturn(keyCommands);
        when(valueCommands.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
        gateway = mock(PaymentGateway.class);
        when(gateway.name()).thenReturn("sandbox");
        when(gateways.active()).thenReturn(Optional.of(gateway));
        when(gateways.forNotifications(anyString())).thenAnswer(call -> gateway.name().equalsIgnoreCase(
                call.getArgument(0)) ? Optional.of(gateway) : Optional.empty());
    }

    private static Charge charge() {
        Charge charge = Charge.open(ChargePurpose.INSPECTION, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("15000"),
                "CRC", "Certificación", "sandbox", Instant.now().plusSeconds(600));
        charge.attachCheckout("sbx", "http://localhost/payments/x");
        return charge;
    }

    @Test
    void aWebhookOfAnotherProviderIsNotFound() {
        given().body("{}").when().post("/payments/webhooks/other").then().statusCode(404);
        verify(chargeService, never()).process(anyString(), any());
    }

    /** A charge opened with the previous provider still notifies after the active provider changed. */
    @Test
    void aWebhookOfAProviderThatIsNoLongerTheActiveOneIsStillVerifiedAndProcessed() {
        PaymentGateway previous = mock(PaymentGateway.class);
        when(previous.name()).thenReturn("cybersource");
        when(gateways.forNotifications("cybersource")).thenReturn(Optional.of(previous));
        PaymentGateway.GatewayEvent event = new PaymentGateway.GatewayEvent("txn:9", PaymentGateway.EventType.PAID,
                UUID.randomUUID(), "crc:x:9", new BigDecimal("15000"), "CRC");
        when(previous.parseWebhook(anyMap(), any())).thenReturn(event);

        given().contentType("application/x-www-form-urlencoded").body("decision=ACCEPT")
                .when().post("/payments/webhooks/cybersource").then().statusCode(204);

        verify(chargeService).process(eq("cybersource"), eq(event));
        verify(gateway, never()).parseWebhook(anyMap(), any());
    }

    @Test
    void anUnsignedWebhookIsRejectedBeforeAnythingIsProcessed() {
        when(gateway.parseWebhook(anyMap(), any())).thenThrow(new PaymentGateway.InvalidSignatureException("bad"));

        given().body("{\"eventId\":\"e1\"}").when().post("/payments/webhooks/sandbox").then().statusCode(401);
        verify(chargeService, never()).process(anyString(), any());
    }

    @Test
    void aSignedWebhookIsProcessed() {
        PaymentGateway.GatewayEvent event = new PaymentGateway.GatewayEvent("e1", PaymentGateway.EventType.PAID,
                UUID.randomUUID(), "sbx", new BigDecimal("15000"), "CRC");
        when(gateway.parseWebhook(anyMap(), any())).thenReturn(event);

        given().body("{\"eventId\":\"e1\"}").when().post("/payments/webhooks/sandbox").then().statusCode(204);
        verify(chargeService).process(eq("sandbox"), eq(event));
    }

    @Test
    void readingAChargeNeedsASession() {
        given().when().get("/payments/charges/" + UUID.randomUUID()).then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void aSellerCannotRefund() {
        given().contentType("application/json").body("{\"reason\":\"x\"}")
                .when().post("/admin/payments/charges/" + UUID.randomUUID() + "/refund").then().statusCode(403);
        verify(chargeService, never()).refund(any(), anyString());
    }

    @Test
    @TestSecurity(user = "staff", roles = "BACKOFFICE")
    void theBackofficeListsButDoesNotRefund() {
        when(queries.list(any(), eq(0), eq(20))).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));

        given().when().get("/admin/payments/charges").then().statusCode(200);
        given().contentType("application/json").body("{\"reason\":\"x\"}")
                .when().post("/admin/payments/charges/" + UUID.randomUUID() + "/refund").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void theAdminRefundsWithAReason() {
        Charge charge = charge();
        when(chargeService.refund(charge.getId(), "No se prestó")).thenReturn(charge);
        // The answer is the charge read again after the refund was sent (once the decision commits).
        when(chargeService.get(charge.getId())).thenReturn(charge);

        given().contentType("application/json").body("{\"reason\":\"\"}")
                .when().post("/admin/payments/charges/" + charge.getId() + "/refund").then().statusCode(400);
        given().contentType("application/json").body("{\"reason\":\"No se prestó\"}")
                .when().post("/admin/payments/charges/" + charge.getId() + "/refund").then().statusCode(200);
        verify(chargeService).refund(charge.getId(), "No se prestó");
    }

    // ---------- add-pagos-cybersource ----------

    @Test
    void aFormEncodedNotificationReachesTheGatewayUntouched() {
        when(gateway.name()).thenReturn("cybersource");
        PaymentGateway.GatewayEvent event = new PaymentGateway.GatewayEvent("txn:1", PaymentGateway.EventType.PAID,
                UUID.randomUUID(), "crc:x:1", new BigDecimal("15000"), "CRC");
        org.mockito.ArgumentCaptor<byte[]> body = org.mockito.ArgumentCaptor.forClass(byte[].class);
        when(gateway.parseWebhook(anyMap(), body.capture())).thenReturn(event);

        given().contentType("application/x-www-form-urlencoded").body("decision=ACCEPT&signature=a%2Bb%3D")
                .when().post("/payments/webhooks/cybersource").then().statusCode(204);
        org.junit.jupiter.api.Assertions.assertEquals("decision=ACCEPT&signature=a%2Bb%3D",
                new String(body.getValue(), java.nio.charset.StandardCharsets.UTF_8));
        verify(chargeService).process(eq("cybersource"), eq(event));
    }

    @Test
    void theBrowserResponseOnlyRedirectsToTheResultPage() {
        when(gateway.name()).thenReturn("cybersource");
        UUID chargeId = UUID.randomUUID();
        when(gateway.parseBrowserReturn(anyMap(), any())).thenReturn(Optional.of(
                new PaymentGateway.BrowserReturn(chargeId, PaymentGateway.ReturnOutcome.DECLINED)));

        given().redirects().follow(false).contentType("application/x-www-form-urlencoded").body("decision=DECLINE")
                .when().post("/payments/returns/cybersource").then().statusCode(303)
                .header("Location", org.hamcrest.Matchers.endsWith("/payments/" + chargeId + "?resultado=declined"));
        verify(chargeService, never()).process(anyString(), any());
    }

    @Test
    void anUnverifiedBrowserResponseGoesToMyPayments() {
        when(gateway.name()).thenReturn("cybersource");
        when(gateway.parseBrowserReturn(anyMap(), any())).thenReturn(Optional.empty());

        given().redirects().follow(false).contentType("application/x-www-form-urlencoded").body("decision=ACCEPT")
                .when().post("/payments/returns/cybersource").then().statusCode(303)
                .header("Location", org.hamcrest.Matchers.endsWith("/mis-pagos"));
        given().redirects().follow(false).body("x").when().post("/payments/returns/other").then().statusCode(303)
                .header("Location", org.hamcrest.Matchers.endsWith("/mis-pagos"));
    }

    @Test
    void theCheckoutFormNeedsASession() {
        given().when().post("/payments/charges/" + UUID.randomUUID() + "/checkout-form").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void thePayerGetsTheSignedFields() {
        UUID chargeId = UUID.randomUUID();
        when(hostedCheckout.form(chargeId, "en")).thenReturn(new CheckoutFormResponse(
                "https://testsecureacceptance.cybersource.com/pay", "POST", java.util.Map.of("amount", "15000.00")));

        given().when().post("/payments/charges/" + chargeId + "/checkout-form?lang=en").then().statusCode(200)
                .body("method", org.hamcrest.Matchers.equalTo("POST"))
                .body("fields.amount", org.hamcrest.Matchers.equalTo("15000.00"));
    }
}
