package ai.motoria.messaging.integration;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the notification of Meta ({@code object=whatsapp_business_account}, {@code entry[].changes[].value}): incoming
 * messages with the profile name, and status updates of outbound messages. Unknown parts are ignored.
 */
public final class WebhookPayloads {

    private WebhookPayloads() {
    }

    public record Inbound(String messageId, String from, String profileName, String type, String text, Instant at) {
    }

    public record StatusUpdate(String messageId, String status, String recipient, String errorCode, Instant at) {
    }

    public record Batch(List<Inbound> messages, List<StatusUpdate> statuses) {
        public boolean isEmpty() {
            return messages.isEmpty() && statuses.isEmpty();
        }
    }

    public static Batch parse(JsonNode root) {
        List<Inbound> messages = new ArrayList<>();
        List<StatusUpdate> statuses = new ArrayList<>();
        if (root == null || !"whatsapp_business_account".equals(root.path("object").asText())) {
            return new Batch(messages, statuses);
        }
        for (JsonNode entry : root.path("entry")) {
            for (JsonNode change : entry.path("changes")) {
                if (!"messages".equals(change.path("field").asText("messages"))) {
                    continue;
                }
                JsonNode value = change.path("value");
                for (JsonNode message : value.path("messages")) {
                    String from = message.path("from").asText(null);
                    String id = message.path("id").asText(null);
                    if (from == null || id == null) {
                        continue;
                    }
                    String type = message.path("type").asText("unknown");
                    messages.add(new Inbound(id, from, profileName(value, from), type, text(message, type),
                            timestamp(message.path("timestamp"))));
                }
                for (JsonNode status : value.path("statuses")) {
                    String id = status.path("id").asText(null);
                    if (id == null) {
                        continue;
                    }
                    JsonNode error = status.path("errors").path(0).path("code");
                    statuses.add(new StatusUpdate(id, status.path("status").asText(""),
                            status.path("recipient_id").asText(null),
                            error.isMissingNode() || error.isNull() ? null : error.asText(),
                            timestamp(status.path("timestamp"))));
                }
            }
        }
        return new Batch(messages, statuses);
    }

    private static String profileName(JsonNode value, String from) {
        for (JsonNode contact : value.path("contacts")) {
            if (from.equals(contact.path("wa_id").asText())) {
                return contact.path("profile").path("name").asText(null);
            }
        }
        return null;
    }

    /** Text of the message; buttons and lists answer with the title the customer tapped. */
    static String text(JsonNode message, String type) {
        return switch (type) {
            case "text" -> message.path("text").path("body").asText(null);
            case "button" -> message.path("button").path("text").asText(null);
            case "interactive" -> {
                JsonNode interactive = message.path("interactive");
                JsonNode reply = interactive.has("button_reply") ? interactive.path("button_reply")
                        : interactive.path("list_reply");
                yield reply.path("title").asText(null);
            }
            default -> null;
        };
    }

    private static Instant timestamp(JsonNode node) {
        long seconds = node.asLong(0);
        return seconds > 0 ? Instant.ofEpochSecond(seconds) : Instant.now();
    }
}
