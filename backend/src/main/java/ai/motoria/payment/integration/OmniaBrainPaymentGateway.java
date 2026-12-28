package ai.motoria.payment.integration;

import ai.motoria.common.port.ExternalChargePort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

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

    /**
     * The request goes to OmniaBrain through the integration (outbox and log of Motoria's database, hence inside a
     * transaction). When it is not accepted at once the refund waits for OmniaBrain's «refunded» event, so it is never
     * reported as retries exhausted.
     */
    @Override
    public RefundResult refund(RefundRequest request) {
        boolean accepted = omniaBrain.refundCharge(new ExternalChargePort.RefundOrder(request.chargeId(),
                request.providerRef(), request.amount(), request.currency()));
        return new RefundResult(accepted, accepted ? "omniabrain" : "pending in OmniaBrain", !accepted);
    }

    @Override
    public boolean refundsInTransaction() {
        return true;
    }
}
