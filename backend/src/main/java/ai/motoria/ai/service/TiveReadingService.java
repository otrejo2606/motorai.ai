package ai.motoria.ai.service;

import ai.motoria.ai.domain.AiInference;
import ai.motoria.ai.domain.AiUseCase;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.exception.LlmUnavailableException;
import ai.motoria.ai.integration.LlmPort;
import ai.motoria.ai.integration.LlmRequest;
import ai.motoria.ai.integration.LlmResponse;
import ai.motoria.common.port.TiveReaderPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Use case TIVE_READING (add-lectura-tive-dekra, design D2): reading of a TIVE card of DEKRA from a photo or a scanned
 * PDF. The answer is only checked for shape here; the inspection module normalizes and validates it and an analyst
 * confirms it. The inference is recorded without the card data.
 */
@ApplicationScoped
public class TiveReadingService implements TiveReaderPort {

    static final List<String> FIELDS = List.of("cardNumber", "plate", "vin", "brand", "style", "model", "modelYear",
            "previousOdometerKm", "odometerKm", "inspectionDate", "reinspectionDeadline", "validUntil", "result",
            "serviceType", "station");
    static final int MAX_DEFECTS = 40;
    static final int MAX_MEASUREMENTS = 10;
    static final int MAX_TEXT = 200;

    @Inject
    LlmPort llmPort;

    @Inject
    AiInferenceRecorder recorder;

    @Inject
    AiCostCalculator costCalculator;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "motoria.ai.provider", defaultValue = "stub")
    String provider;

    @ConfigProperty(name = "motoria.ai.model", defaultValue = "stub-model")
    String model;

    @ConfigProperty(name = "motoria.ai.max-output-tokens", defaultValue = "4000")
    int maxOutputTokens;

    @Override
    public TiveReading read(Request request) {
        ObjectNode inputRefs = objectMapper.createObjectNode();
        inputRefs.put("images", request.imagesBase64() == null ? 0 : request.imagesBase64().size());
        AiInference inference = AiInference.start(AiUseCase.TIVE_READING, provider, model,
                AiPrompts.TIVE_PROMPT_VERSION, request.listingId(), inputRefs.toString(), null);
        LlmResponse response;
        try {
            response = llmPort.complete(new LlmRequest(AiUseCase.TIVE_READING, AiPrompts.TIVE_SYSTEM, "{}",
                    request.imagesBase64() == null ? List.of() : request.imagesBase64(), maxOutputTokens, true));
        } catch (LlmUnavailableException exception) {
            Log.warnv("TIVE reading failed for listing {0}: {1}", request.listingId(), exception.getCode());
            return fail(inference, exception.getCode(), null);
        }
        TiveReading reading;
        try {
            reading = parse(objectMapper.readTree(response.content()), inference);
        } catch (IOException | RuntimeException exception) {
            return fail(inference, AiErrorCodes.AI_OUTPUT_INVALID, response.latencyMs());
        }
        inference.succeed("{\"fields\":" + reading.fields().size() + ",\"defects\":" + reading.defects().size() + "}",
                BigDecimal.ZERO, "fields=" + reading.fields().size(), response.latencyMs(), response.inputTokens(),
                response.outputTokens(), costCalculator.cost(response.inputTokens(), response.outputTokens()));
        recorder.save(inference);
        return reading;
    }

    /** Shape of the answer only: known fields, strings cut to their maximum; the values are checked by the caller. */
    static TiveReading parse(JsonNode root, AiInference inference) {
        if (root == null || !root.isObject() || !root.path("fields").isObject()) {
            throw new IllegalArgumentException("fields missing");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        for (String name : FIELDS) {
            JsonNode node = root.path("fields").path(name);
            String value = node.isNumber() ? node.asText() : text(node, 80);
            if (value != null) {
                fields.put(name, value);
            }
        }
        List<Defect> defects = new ArrayList<>();
        for (JsonNode node : root.path("defects")) {
            if (defects.size() >= MAX_DEFECTS) {
                break;
            }
            String description = text(node.path("description"), MAX_TEXT);
            String group = text(node.path("group"), 80);
            if (description == null && group == null) {
                continue;
            }
            defects.add(new Defect(text(node.path("code"), 12), group, description, text(node.path("rating"), 20)));
        }
        List<Measurement> measurements = new ArrayList<>();
        for (JsonNode node : root.path("measurements")) {
            if (measurements.size() >= MAX_MEASUREMENTS) {
                break;
            }
            String value = text(node.path("value"), MAX_TEXT);
            if (value != null) {
                measurements.add(new Measurement(text(node.path("kind"), 12), value));
            }
        }
        return new TiveReading(true, null, inference == null ? null : inference.getId(), Map.copyOf(fields),
                List.copyOf(defects), List.copyOf(measurements));
    }

    private static String text(JsonNode node, int max) {
        if (node == null || !node.isTextual() || node.asText().isBlank()) {
            return null;
        }
        String value = node.asText().trim();
        return value.length() > max ? value.substring(0, max) : value;
    }

    private TiveReading fail(AiInference inference, String code, Long latencyMs) {
        inference.fail(code, latencyMs);
        recorder.save(inference);
        return TiveReading.failed(inference.getId(), code);
    }
}
