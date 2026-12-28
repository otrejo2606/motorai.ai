package ai.motoria.omniabrain.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** JSON envelope of an event, both ways: {@code eventId, type, version, idempotencyKey, occurredAt, data}. */
public final class Envelopes {

    private Envelopes() {
    }

    public static byte[] outbound(ObjectMapper mapper, OmniaBrainTransport.OutboundMessage message) {
        try {
            ObjectNode node = mapper.createObjectNode();
            node.put("eventId", message.eventId().toString());
            node.put("type", message.type());
            node.put("version", message.version());
            node.put("idempotencyKey", message.idempotencyKey());
            node.put("occurredAt", message.occurredAt().toString());
            node.set("data", mapper.readTree(message.dataJson()));
            return mapper.writeValueAsString(node).getBytes(StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
