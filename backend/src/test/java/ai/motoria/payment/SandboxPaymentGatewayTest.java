package ai.motoria.payment;

import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.integration.SandboxPaymentGateway;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** OWASP A08: a webhook is trusted only with a valid signature over the exact body. */
class SandboxPaymentGatewayTest {

    private SandboxPaymentGateway gateway;
    private final UUID chargeId = UUID.randomUUID();

    @BeforeEach
    void setUp() throws Exception {
        gateway = new SandboxPaymentGateway();
        setField("secret", Optional.of("test-secret"));
        setField("checkoutBaseUrl", "https://motoria.test/");
        setField("objectMapper", new ObjectMapper());
    }

    private void setField(String name, Object value) throws Exception {
        var field = SandboxPaymentGateway.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(gateway, value);
    }

    private byte[] body() {
        return ("{\"eventId\":\"e1\",\"type\":\"PAID\",\"chargeId\":\"" + chargeId
                + "\",\"providerRef\":\"sbx\",\"amount\":\"15000.00\",\"currency\":\"CRC\"}").getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void aSignedEventIsRead() {
        byte[] body = body();
        PaymentGateway.GatewayEvent event = gateway.parseWebhook(Map.of("X-Sandbox-Signature", gateway.sign(body)), body);

        assertEquals("e1", event.eventId());
        assertEquals(PaymentGateway.EventType.PAID, event.type());
        assertEquals(chargeId, event.chargeId());
        assertEquals(0, new BigDecimal("15000").compareTo(event.amount()));
    }

    @Test
    void aTamperedBodyIsRejected() {
        byte[] body = body();
        String signature = gateway.sign(body);
        byte[] tampered = new String(body, StandardCharsets.UTF_8).replace("15000.00", "1.00").getBytes(StandardCharsets.UTF_8);

        assertThrows(PaymentGateway.InvalidSignatureException.class,
                () -> gateway.parseWebhook(Map.of("X-Sandbox-Signature", signature), tampered));
    }

    @Test
    void aMissingSignatureIsRejected() {
        assertThrows(PaymentGateway.InvalidSignatureException.class, () -> gateway.parseWebhook(Map.of(), body()));
    }

    @Test
    void theCheckoutIsThePortalPageOfTheCharge() {
        PaymentGateway.Checkout checkout = gateway.createCheckout(
                new PaymentGateway.CheckoutRequest(chargeId, BigDecimal.TEN, "CRC", "x", "y"));

        assertEquals("https://motoria.test/payments/" + chargeId, checkout.url());
    }
}
