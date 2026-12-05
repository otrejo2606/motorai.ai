package ai.motoria.ai.integration;

import ai.motoria.ai.exception.AiErrorCodes;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Client of Motoria's own inspection vision service (design D4 of add-inspeccion-ia-certificacion), same pattern as
 * {@code HttpPhotoAngleClassifierAdapter} of the media module: POST {url} with JSON
 * {"photos": [{"slot", "mimeType", "imageBase64"}]}; the answer is one JSON object with "modelVersion",
 * "overallConfidence", "damages", "color", "otherVehicleSlots", "editSuspectedSlots" and, only when the service has
 * OCR (owner gate 0.3), "odometer", "vin" and "plate". The contract is in the design (section D4). The URL comes from
 * MOTORIA_INSPECTION_VISION_URL; a token is optional (the service runs on the private network). The images are never
 * logged.
 */
@ApplicationScoped
@Typed(HttpInspectionVisionModelAdapter.class)
public class HttpInspectionVisionModelAdapter implements InspectionVisionModelPort {

    public static final String PROVIDER = "http";
    static final String MIME_TYPE = "image/jpeg";
    private static final int MAX_MODEL_VERSION = 60;

    private final ObjectMapper objectMapper;
    private final Optional<String> url;
    private final Optional<String> token;
    private final Duration timeout;
    private final HttpClient httpClient;

    @Inject
    public HttpInspectionVisionModelAdapter(
            ObjectMapper objectMapper,
            @ConfigProperty(name = "motoria.ai.inspection-vision.url") Optional<String> url,
            @ConfigProperty(name = "motoria.ai.inspection-vision.token") Optional<String> token,
            @ConfigProperty(name = "motoria.ai.inspection-vision.timeout", defaultValue = "PT60S") Duration timeout) {
        this.objectMapper = objectMapper;
        this.url = url;
        this.token = token;
        this.timeout = timeout;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    @Override
    public String providerName() {
        return PROVIDER;
    }

    @Override
    public InspectionVisionModelAnswer analyze(List<InspectionVisionModelPhoto> photos) {
        String endpoint = url.filter(value -> !value.isBlank())
                .map(String::trim)
                .orElseThrow(() -> new InspectionVisionModelUnavailableException(AiErrorCodes.AI_NOT_CONFIGURED,
                        "The inspection vision URL is not configured"));
        long start = System.nanoTime();
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody(photos)));
            token.filter(value -> !value.isBlank())
                    .ifPresent(value -> builder.header("Authorization", "Bearer " + value.trim()));
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            long latencyMs = (System.nanoTime() - start) / 1_000_000L;
            return parse(response.statusCode(), response.body(), latencyMs);
        } catch (IllegalArgumentException exception) {
            throw new InspectionVisionModelUnavailableException(AiErrorCodes.AI_NOT_CONFIGURED,
                    "The inspection vision URL is not valid", exception);
        } catch (IOException exception) {
            throw new InspectionVisionModelUnavailableException(AiErrorCodes.AI_UNAVAILABLE,
                    "The inspection vision service is not reachable", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new InspectionVisionModelUnavailableException(AiErrorCodes.AI_UNAVAILABLE,
                    "The inspection vision call was interrupted", exception);
        }
    }

    String requestBody(List<InspectionVisionModelPhoto> photos) {
        ObjectNode body = objectMapper.createObjectNode();
        ArrayNode items = body.putArray("photos");
        for (InspectionVisionModelPhoto photo : photos) {
            items.addObject()
                    .put("slot", photo.slot())
                    .put("mimeType", MIME_TYPE)
                    .put("imageBase64", photo.jpegBase64());
        }
        return body.toString();
    }

    /**
     * Reads the answer of the inference service. 400, 415 and 422 mean the service could not read a photo; 401 and
     * 403 mean a configuration problem; any other status outside 2xx, an unreadable body or a body without model
     * version makes the analysis fail (the inspection goes to the analyst). The content is validated afterwards by
     * {@code InspectionVisionValidator}.
     */
    InspectionVisionModelAnswer parse(int status, String body, long latencyMs) {
        if (status == 400 || status == 415 || status == 422) {
            throw new InspectionVisionModelUnavailableException(AiErrorCodes.AI_DOCUMENT_UNREADABLE,
                    "The inspection vision service could not read the photos (status " + status + ")");
        }
        if (status == 401 || status == 403) {
            throw new InspectionVisionModelUnavailableException(AiErrorCodes.AI_NOT_CONFIGURED,
                    "The inspection vision service refused the call (status " + status + ")");
        }
        if (status < 200 || status >= 300) {
            throw new InspectionVisionModelUnavailableException(AiErrorCodes.AI_UNAVAILABLE,
                    "The inspection vision service returned status " + status);
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(body == null ? "" : body);
        } catch (IOException exception) {
            throw invalid("The inspection vision answer is not JSON");
        }
        if (root == null || !root.isObject()) {
            throw invalid("The inspection vision answer is not a JSON object");
        }
        String modelVersion = root.path("modelVersion").asText("").trim();
        if (modelVersion.isEmpty()) {
            throw invalid("The inspection vision answer has no model version");
        }
        if (modelVersion.length() > MAX_MODEL_VERSION) {
            modelVersion = modelVersion.substring(0, MAX_MODEL_VERSION);
        }
        return new InspectionVisionModelAnswer(body, modelVersion, latencyMs);
    }

    private InspectionVisionModelUnavailableException invalid(String message) {
        return new InspectionVisionModelUnavailableException(AiErrorCodes.AI_OUTPUT_INVALID, message);
    }
}
