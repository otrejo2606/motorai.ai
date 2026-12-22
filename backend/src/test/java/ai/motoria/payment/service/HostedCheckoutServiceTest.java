package ai.motoria.payment.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.dto.CheckoutFormResponse;
import ai.motoria.payment.exception.PaymentErrorCodes;
import ai.motoria.payment.integration.PaymentGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Audit #10: a payment form is not issued when the charge is about to expire. */
class HostedCheckoutServiceTest {

    private final HostedCheckoutService service = new HostedCheckoutService();
    private final PaymentGateway gateway = mock(PaymentGateway.class);

    @BeforeEach
    void setUp() {
        service.queries = mock(PaymentQueryService.class);
        service.gateways = mock(PaymentGateways.class);
        service.settings = new PaymentSettings();
        service.settings.checkoutTtl = Duration.ofMinutes(30);
        service.settings.checkoutFormMinRemaining = Duration.ofMinutes(5);
        when(service.gateways.find("cybersource")).thenReturn(Optional.of(gateway));
        when(gateway.usesHostedForm()).thenReturn(true);
        when(gateway.hostedForm(any())).thenReturn(Optional.of(new PaymentGateway.HostedForm("https://pay.example",
                Map.of("signature", "x"))));
    }

    private Charge chargeExpiringIn(Duration remaining) {
        Charge charge = Charge.open(ChargePurpose.INSPECTION, UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("15000.00"), "CRC", "Certificación", "cybersource", Instant.now().plus(remaining));
        charge.attachCheckout("crc:" + charge.getId(), "http://localhost/payments/" + charge.getId());
        when(service.queries.own(charge.getId())).thenReturn(charge);
        return charge;
    }

    @Test
    void theFormIsIssuedWhileThereIsTimeToPay() {
        Charge charge = chargeExpiringIn(Duration.ofMinutes(20));

        CheckoutFormResponse form = service.form(charge.getId(), "es");

        assertEquals("https://pay.example", form.action());
    }

    @Test
    void noFormIsIssuedInTheLastMinutes() {
        Charge charge = chargeExpiringIn(Duration.ofMinutes(2));

        InvalidStateException error = assertThrows(InvalidStateException.class, () -> service.form(charge.getId(), "es"));

        assertEquals(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE, error.getCode());
        verify(gateway, never()).hostedForm(any());
    }

    @Test
    void theMarginIsNeverMoreThanHalfTheCheckoutTime() {
        service.settings.checkoutTtl = Duration.ofMinutes(4);
        assertEquals(Duration.ofMinutes(2), service.settings.checkoutFormMinRemaining());
        Charge charge = chargeExpiringIn(Duration.ofMinutes(3));

        assertEquals("https://pay.example", service.form(charge.getId(), "es").action());
    }
}
