package ai.motoria.omniabrain.integration;

import ai.motoria.common.port.ExternalChargePort.ChargeLink;
import ai.motoria.common.port.ExternalChargePort.ChargeOrder;
import ai.motoria.common.port.ExternalChargePort.RefundOrder;
import ai.motoria.omniabrain.service.OmniaBrainSettings;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OmniaBrain simulator for the demo (task 3.2). Confirms every event at once and answers charges with the portal page,
 * where the payer presses a clearly marked demo button. Refunds are accepted and a «charge refunded» webhook with a
 * DEMO credit note follows. Nothing leaves Motoria; never moves money.
 */
@ApplicationScoped
public class SimulatorOmniaBrainTransport implements OmniaBrainTransport {

    /** Prefix of every fake document key: no real electronic invoice ever starts with it. */
    public static final String DEMO_PREFIX = "DEMO-";

    @Inject
    OmniaBrainSettings settings;

    @Inject
    Event<SimulatedWebhook> webhooks;

    @Override
    public String name() {
        return OmniaBrainSettings.SIMULATOR;
    }

    @Override
    public Delivery deliver(OutboundMessage message) {
        return new Delivery("SIM-" + message.eventId(), true);
    }

    @Override
    public ChargeLink requestCharge(ChargeOrder order, OmniaBrainPort.Customer customer) {
        return new ChargeLink("SIM-CH-" + order.chargeId(), settings.portalUrl("/payments/" + order.chargeId()));
    }

    @Override
    public boolean refund(RefundOrder order) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("chargeId", order.chargeId().toString());
        data.put("externalChargeId", order.externalChargeId());
        data.put("amount", order.amount().toPlainString());
        data.put("currency", order.currency());
        data.put("creditNoteKey", demoKey("NC"));
        data.put("creditNoteUrl", settings.portalUrl("/payments/" + order.chargeId() + "#nota-credito-demo"));
        webhooks.fire(new SimulatedWebhook(OmniaBrainEventTypes.CHARGE_REFUNDED, data));
        return true;
    }

    /** A fake key, visibly marked: DEMO-FE-yyyyMMddHHmmss-xxxx. */
    public static String demoKey(String kind) {
        String stamp = java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                .withZone(java.time.ZoneOffset.UTC).format(java.time.Instant.now());
        return DEMO_PREFIX + kind + "-" + stamp + "-" + java.util.UUID.randomUUID().toString().substring(0, 4);
    }
}
