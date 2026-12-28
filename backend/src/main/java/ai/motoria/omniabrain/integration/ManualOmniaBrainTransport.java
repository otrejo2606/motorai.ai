package ai.motoria.omniabrain.integration;

import ai.motoria.common.port.ExternalChargePort.ChargeLink;
import ai.motoria.common.port.ExternalChargePort.ChargeOrder;
import ai.motoria.common.port.ExternalChargePort.RefundOrder;
import ai.motoria.omniabrain.service.OmniaBrainSettings;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Default adapter while OmniaBrain's documentation is pending (design D7): nothing leaves Motoria. Events stay in the
 * outbox as MANUAL for the operator to load in OmniaBrain (backoffice export) and mark handled; the charge page tells
 * the payer that the team sends the payment instructions, and an operator records the payment and its invoice by hand.
 */
@ApplicationScoped
public class ManualOmniaBrainTransport implements OmniaBrainTransport {

    @Inject
    OmniaBrainSettings settings;

    @Override
    public String name() {
        return OmniaBrainSettings.MANUAL;
    }

    @Override
    public boolean manual() {
        return true;
    }

    @Override
    public Delivery deliver(OutboundMessage message) {
        throw new TransportException("The manual adapter does not send events", false);
    }

    @Override
    public ChargeLink requestCharge(ChargeOrder order, OmniaBrainPort.Customer customer) {
        return new ChargeLink("MAN-" + order.chargeId(), settings.portalUrl("/payments/" + order.chargeId()));
    }

    /** The refund is made by hand in OmniaBrain; the operator records it (credit note) in the backoffice. */
    @Override
    public boolean refund(RefundOrder order) {
        return false;
    }
}
