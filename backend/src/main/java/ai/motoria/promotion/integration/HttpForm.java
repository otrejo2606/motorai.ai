package ai.motoria.promotion.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Small JSON-over-HTTP helper for the publishers. Error messages are stripped of the secret before they leave.
 */
final class HttpForm {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final HttpClient client;
    private final String secret;

    HttpForm(HttpClient client, String secret) {
        this.client = client;
        this.secret = secret;
    }

    JsonNode postForm(String url, Map<String, String> fields) {
        String body = fields.entrySet().stream()
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return send(request);
    }

    JsonNode postJson(String url, Object payload, String bearer) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(TIMEOUT)
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .header("Authorization", "Bearer " + bearer)
                    .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(payload)))
                    .build();
            return send(request);
        } catch (IOException exception) {
            throw new SocialPublishException("Cannot encode the request", exception);
        }
    }

    JsonNode get(String url) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT).GET().build();
        return send(request);
    }

    private JsonNode send(HttpRequest request) {
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode body = response.body() == null || response.body().isBlank()
                    ? JSON.createObjectNode() : JSON.readTree(response.body());
            if (response.statusCode() >= 400) {
                throw new SocialPublishException(safe("HTTP " + response.statusCode() + ": " + errorMessage(body)));
            }
            return body;
        } catch (IOException exception) {
            throw new SocialPublishException(safe("Network error: " + exception.getMessage()), exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new SocialPublishException("Interrupted", exception);
        }
    }

    static String errorMessage(JsonNode body) {
        JsonNode error = body.path("error");
        if (error.isObject()) {
            String message = error.path("message").asText("");
            return message.isBlank() ? error.path("code").asText("unknown error") : message;
        }
        return body.toString().length() > 200 ? body.toString().substring(0, 200) : body.toString();
    }

    String safe(String message) {
        String value = message == null ? "" : message;
        if (secret != null && !secret.isBlank()) {
            value = value.replace(secret, "***");
        }
        return value.length() > 400 ? value.substring(0, 400) : value;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
