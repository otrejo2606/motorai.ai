package ai.motoria.payment.integration;

import ai.motoria.common.port.ExternalChargePort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Payment provider backed by OmniaBrain (add-integracion-omniabrain, design D3), selected with
 * {@code motoria.payment.provider=omniabrain} and only usable with {@code motoria.omniabrain.enabled=true}. Motoria asks
 * OmniaBrain for the charge and sends the payer to its payment link; the service starts when the signed «paid» webhook
 * arrives at {@code /integrations/omniabrain/webhook} (never at {@code /payments/webhooks/omniabrain}).
 */
@ApplicationScoped
public class OmniaBrainPaymentGateway implements PaymentGateway {

    public static final String NAME = "omniabrain";

    @Inject
    ExternalChargePort omniaBrain;

    @Override
    public String name() {
        return NAME;
    }

    public boolean enabled() {
        return omniaBrain.enabled();
    }

    @Override
    public boolean simulated() {
        return omniaBrain.enabled() && omniaBrain.simulated();
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        ExternalChargePort.ChargeLink link = omniaBrain.requestCharge(new ExternalChargePort.ChargeOrder(
                request.chargeId(), request.purpose(), request.payerId(), request.amount(), request.currency(),
                request.description(), request.returnUrl()));
        return new Checkout(link.externalChargeId(), link.paymentUrl());
    }

    /** OmniaBrain webhooks go through the integration endpoint, which verifies its own signature. */
    @Override
    public GatewayEvent parseWebhook(Map<String, String> headers, byte[] body) {
        throw new InvalidSignatureException("OmniaBrain events are received at /integrations/omniabrain/webhook");
    }

    @Override
    public RefundResult refund(String providerRef, BigDecimal amount, String currency) {
        throw new UnsupportedOperationException("Use refund(chargeId, ...) for OmniaBrain");
    }

    public RefundResult refund(java.util.UUID chargeId, String providerRef, BigDecimal amount, String currency) {
        boolean accepted = omniaBrain.refundCharge(new ExternalChargePort.RefundOrder(chargeId, providerRef, amount,
                currency));
        return new RefundResult(accepted, accepted ? "omniabrain" : "pending in OmniaBrain");
    }
}
