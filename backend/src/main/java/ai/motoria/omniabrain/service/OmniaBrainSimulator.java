package ai.motoria.omniabrain.service;

import ai.motoria.omniabrain.domain.ContractSource;
import ai.motoria.omniabrain.integration.SimulatedWebhook;
import ai.motoria.omniabrain.integration.OmniaBrainEventTypes;
import ai.motoria.omniabrain.integration.OmniaBrainSignature;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Demo simulator of OmniaBrain (task 3.2): builds the webhook OmniaBrain would send, signs it with the webhook secret
 * and runs it through the same verification and processing as a real one. Only with {@code adapter=simulator}.
 */
@ApplicationScoped
public class OmniaBrainSimulator {

    @Inject
    OmniaBrainSettings settings;

    @Inject
    ObjectMapper mapper;

    @Inject
    InboundWebhookService webhooks;

    public InboundWebhookService.Result emit(String type, Map<String, Object> data) {
        if (!settings.simulator()) {
            throw new IllegalStateException("The OmniaBrain simulator is not active");
        }
        ObjectNode node = mapper.createObjectNode();
        node.put("eventId", "SIM-EVT-" + UUID.randomUUID());
        node.put("type", type);
        node.put("version", OmniaBrainEventTypes.SCHEMA_VERSION);
        node.put("occurredAt", Instant.now().toString());
        node.set("data", mapper.valueToTree(data));
        byte[] body;
        try {
            body = mapper.writeValueAsString(node).getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
        long timestamp = Instant.now().getEpochSecond();
        String secret = settings.webhookSecret().orElseThrow();
        Map<String, String> headers = new HashMap<>();
        headers.put(settings.timestampHeader(), Long.toString(timestamp));
        headers.put(settings.signatureHeader(), OmniaBrainSignature.sign(secret, timestamp, body));
        return webhooks.receive(headers, body, ContractSource.SIMULATOR);
    }

    /** Webhooks the simulator answers with (a refund's credit note), once the change that caused them commits. */
    void afterCommit(@Observes(during = TransactionPhase.AFTER_SUCCESS) SimulatedWebhook webhook) {
        if (settings.simulator()) {
            emit(webhook.type(), webhook.data());
        }
    }
}
