package ai.motoria.omniabrain.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A verified inbound event: {@code eventId, type, occurredAt, data}. */
public record InboundEnvelope(String eventId, String type, Instant occurredAt, JsonNode data) {

    /** @throws IllegalArgumentException when the body is not a valid envelope */
    public static InboundEnvelope parse(ObjectMapper mapper, byte[] body) {
        JsonNode node;
        try {
            node = mapper.readTree(body);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Body is not JSON");
        }
        if (node == null || !node.isObject()) {
            throw new IllegalArgumentException("Body is not a JSON object");
        }
        String eventId = required(node, "eventId");
        if (eventId.length() > 120) {
            throw new IllegalArgumentException("eventId too long");
        }
        String type = required(node, "type");
        Instant occurredAt = node.hasNonNull("occurredAt") ? instant(node.get("occurredAt").asText()) : null;
        JsonNode data = node.path("data");
        if (!data.isObject()) {
            throw new IllegalArgumentException("data must be an object");
        }
        return new InboundEnvelope(eventId, type, occurredAt, data);
    }

    public String text(String field) {
        JsonNode value = data.path(field);
        return value.isMissingNode() || value.isNull() || value.asText().isBlank() ? null : value.asText().strip();
    }

    public String requiredText(String field) {
        String value = text(field);
        if (value == null) {
            throw new IllegalArgumentException("Missing " + field);
        }
        return value;
    }

    public UUID uuid(String field) {
        String value = text(field);
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid " + field);
        }
    }

    public UUID requiredUuid(String field) {
        UUID value = uuid(field);
        if (value == null) {
            throw new IllegalArgumentException("Missing " + field);
        }
        return value;
    }

    public BigDecimal decimal(String field) {
        String value = text(field);
        try {
            return value == null ? null : new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid " + field);
        }
    }

    public Integer integer(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (!value.canConvertToInt()) {
            throw new IllegalArgumentException("Invalid " + field);
        }
        return value.asInt();
    }

    public Instant instantField(String field) {
        String value = text(field);
        return value == null ? null : instant(value);
    }

    public List<String> strings(String field) {
        List<String> values = new ArrayList<>();
        JsonNode array = data.path(field);
        if (array.isArray()) {
            array.forEach(item -> {
                if (item.isTextual() && !item.asText().isBlank()) {
                    values.add(item.asText());
                }
            });
        }
        return values;
    }

    private static String required(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Missing " + field);
        }
        return value.asText().strip();
    }

    private static Instant instant(String value) {
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Invalid date " + value);
        }
    }
}
