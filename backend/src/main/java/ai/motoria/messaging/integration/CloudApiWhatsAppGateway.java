package ai.motoria.messaging.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;

/**
 * Meta WhatsApp Cloud API (motoria.whatsapp.gateway=cloud-api): {@code POST {graph}/{version}/{phone-number-id}/messages}
 * with the access token as Bearer. The token only comes from the secrets manager (environment). Texts and numbers are
 * never logged; errors carry Meta's code only.
 */
public class CloudApiWhatsAppGateway implements WhatsAppGateway {

    public static final String NAME = "cloud-api";
    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    private final HttpClient client;
    private final ObjectMapper mapper;
    private final String graphUrl;
    private final String apiVersion;
    private final String phoneNumberId;
    private final String accessToken;

    public CloudApiWhatsAppGateway(HttpClient client, ObjectMapper mapper, String graphUrl, String apiVersion,
                                   String phoneNumberId, String accessToken) {
        this.client = Objects.requireNonNull(client);
        this.mapper = Objects.requireNonNull(mapper);
        this.graphUrl = graphUrl == null ? "" : (graphUrl.endsWith("/") ? graphUrl.substring(0, graphUrl.length() - 1) : graphUrl);
        this.apiVersion = apiVersion;
        this.phoneNumberId = phoneNumberId;
        this.accessToken = accessToken;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean configured() {
        return !blank(graphUrl) && !blank(apiVersion) && !blank(phoneNumberId) && !blank(accessToken);
    }

    @Override
    public SendResult sendText(String to, String body) {
        return post(textPayload(mapper, to, body));
    }

    @Override
    public SendResult sendTemplate(String to, TemplateMessage template) {
        return post(templatePayload(mapper, to, template));
    }

    String endpoint() {
        return graphUrl + "/" + apiVersion + "/" + phoneNumberId + "/messages";
    }

    static ObjectNode textPayload(ObjectMapper mapper, String to, String body) {
        ObjectNode root = base(mapper, to, "text");
        ObjectNode text = root.putObject("text");
        text.put("preview_url", true);
        text.put("body", body);
        return root;
    }

    static ObjectNode templatePayload(ObjectMapper mapper, String to, TemplateMessage template) {
        ObjectNode root = base(mapper, to, "template");
        ObjectNode node = root.putObject("template");
        node.put("name", template.name());
        node.putObject("language").put("code", template.language());
        if (!template.bodyParameters().isEmpty()) {
            ArrayNode components = node.putArray("components");
            ObjectNode body = components.addObject();
            body.put("type", "body");
            ArrayNode parameters = body.putArray("parameters");
            for (String value : template.bodyParameters()) {
                parameters.addObject().put("type", "text").put("text", value);
            }
        }
        return root;
    }

    private static ObjectNode base(ObjectMapper mapper, String to, String type) {
        ObjectNode root = mapper.createObjectNode();
        root.put("messaging_product", "whatsapp");
        root.put("recipient_type", "individual");
        root.put("to", to);
        root.put("type", type);
        return root;
    }

    /** The id Meta gives the accepted message ({@code messages[0].id}). */
    static String messageId(JsonNode response) {
        String id = response.path("messages").path(0).path("id").asText(null);
        if (id == null || id.isBlank()) {
            throw new WhatsAppSendException("NO_ID", "Meta did not return a message id");
        }
        return id;
    }

    /** Meta's error code ({@code error.code}), or the HTTP status when the body has none. */
    static String errorCode(JsonNode response, int httpStatus) {
        JsonNode code = response == null ? null : response.path("error").path("code");
        return code != null && !code.isMissingNode() && !code.isNull() ? code.asText() : "HTTP_" + httpStatus;
    }

    private SendResult post(ObjectNode payload) {
        if (!configured()) {
            throw new WhatsAppSendException("NOT_CONFIGURED", "The WhatsApp Cloud API is not configured");
        }
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(endpoint()))
                    .timeout(TIMEOUT)
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                    .build();
        } catch (IOException exception) {
            throw new WhatsAppSendException("SERIALIZATION", "Could not write the message", exception);
        }
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException exception) {
            throw new WhatsAppSendException("NETWORK", "WhatsApp could not be reached", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new WhatsAppSendException("INTERRUPTED", "Interrupted", exception);
        }
        JsonNode body = read(response.body());
        if (response.statusCode() / 100 != 2) {
            throw new WhatsAppSendException(errorCode(body, response.statusCode()), "WhatsApp refused the message");
        }
        return new SendResult(messageId(body));
    }

    private JsonNode read(String body) {
        try {
            return body == null || body.isBlank() ? mapper.createObjectNode() : mapper.readTree(body);
        } catch (IOException exception) {
            return mapper.createObjectNode();
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
