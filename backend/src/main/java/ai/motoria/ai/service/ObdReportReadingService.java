package ai.motoria.ai.service;

import ai.motoria.ai.domain.AiInference;
import ai.motoria.ai.domain.AiUseCase;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.exception.LlmUnavailableException;
import ai.motoria.ai.integration.LlmPort;
import ai.motoria.ai.integration.LlmRequest;
import ai.motoria.ai.integration.LlmResponse;
import ai.motoria.common.port.ObdReportReaderPort;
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
import java.util.List;

/**
 * Use case OBD_REPORT_READING (add-lectura-obd, design D2): fallback reading of a scanner report of any scanner when the
 * rules cannot read it (photo, scanned PDF, odd text). The answer is only checked for shape here; the inspection module
 * validates every code with its own format rules and the workshop confirms it. The inference is recorded without the
 * report text.
 */
@ApplicationScoped
public class ObdReportReadingService implements ObdReportReaderPort {

    static final int MAX_CODES = 60;
    static final int MAX_TEXT = 300;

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
    public ObdReading read(Request request) {
        ObjectNode inputRefs = objectMapper.createObjectNode();
        inputRefs.put("protocol", request.protocol().name());
        inputRefs.put("textChars", request.text() == null ? 0 : request.text().length());
        inputRefs.put("images", request.imagesBase64() == null ? 0 : request.imagesBase64().size());
        AiInference inference = AiInference.start(AiUseCase.OBD_REPORT_READING, provider, model,
                AiPrompts.OBD_REPORT_PROMPT_VERSION, request.inspectionId(), inputRefs.toString(), null);
        ObjectNode content = objectMapper.createObjectNode();
        content.put("protocol", request.protocol().name());
        if (request.text() != null) {
            content.put("reportText", request.text());
        }
        LlmResponse response;
        try {
            response = llmPort.complete(new LlmRequest(AiUseCase.OBD_REPORT_READING, AiPrompts.OBD_REPORT_SYSTEM,
                    content.toString(), request.imagesBase64() == null ? List.of() : request.imagesBase64(),
                    maxOutputTokens, true));
        } catch (LlmUnavailableException exception) {
            Log.warnv("OBD report reading failed for inspection {0}: {1}", request.inspectionId(), exception.getCode());
            return fail(inference, exception.getCode(), null);
        }
        ObdReading reading;
        try {
            reading = parse(objectMapper.readTree(response.content()), inference);
        } catch (IOException | RuntimeException exception) {
            return fail(inference, AiErrorCodes.AI_OUTPUT_INVALID, response.latencyMs());
        }
        inference.succeed("{\"codes\":" + reading.codes().size() + "}", BigDecimal.ZERO,
                "codes=" + reading.codes().size(), response.latencyMs(), response.inputTokens(), response.outputTokens(),
                costCalculator.cost(response.inputTokens(), response.outputTokens()));
        recorder.save(inference);
        return reading;
    }

    /** Shape of the answer only: strings cut to their maximum; the format of each code is checked by the caller. */
    static ObdReading parse(JsonNode root, AiInference inference) {
        if (root == null || !root.isObject() || !root.path("codes").isArray()) {
            throw new IllegalArgumentException("codes missing");
        }
        List<Code> codes = new ArrayList<>();
        for (JsonNode node : root.path("codes")) {
            if (codes.size() >= MAX_CODES) {
                break;
            }
            String code = text(node.path("code"), 10);
            if (code == null) {
                continue;
            }
            codes.add(new Code(code, text(node.path("status"), 12), text(node.path("scannerDescription"), MAX_TEXT)));
        }
        Integer km = root.path("odometerKm").canConvertToInt() && root.path("odometerKm").asInt() > 0
                ? root.path("odometerKm").asInt() : null;
        return new ObdReading(true, null, inference == null ? null : inference.getId(), List.copyOf(codes),
                text(root.path("vin"), 17), km);
    }

    private static String text(JsonNode node, int max) {
        if (node == null || !node.isTextual() || node.asText().isBlank()) {
            return null;
        }
        String value = node.asText().trim();
        return value.length() > max ? value.substring(0, max) : value;
    }

    private ObdReading fail(AiInference inference, String code, Long latencyMs) {
        inference.fail(code, latencyMs);
        recorder.save(inference);
        return ObdReading.failed(inference.getId(), code);
    }
}
