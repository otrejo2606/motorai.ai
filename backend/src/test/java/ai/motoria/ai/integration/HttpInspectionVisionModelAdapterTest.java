package ai.motoria.ai.integration;

import ai.motoria.ai.exception.AiErrorCodes;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Contract of Motoria's own inspection vision service (design D4 of add-inspeccion-ia-certificacion), same checks as
 * HttpPhotoAngleClassifierAdapterTest. Fictitious data.
 */
class HttpInspectionVisionModelAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpInspectionVisionModelAdapter adapter = new HttpInspectionVisionModelAdapter(
            objectMapper, Optional.of("http://10.90.0.10:8001/v1/inspect"), Optional.empty(), Duration.ofSeconds(2));

    @Test
    void aValidAnswerShouldKeepTheBodyAndTheModelVersion() {
        String body = """
                {"modelVersion": "inspection-vision-2027.01", "overallConfidence": 0.71, "damages": [],
                 "color": {"value": "WHITE", "slot": "FRONT", "confidence": 0.9},
                 "otherVehicleSlots": [], "editSuspectedSlots": []}
                """;

        InspectionVisionModelAnswer answer = adapter.parse(200, body, 42L);

        assertEquals("inspection-vision-2027.01", answer.modelVersion());
        assertEquals(body, answer.body());
        assertEquals(42L, answer.latencyMs());
    }

    @Test
    void statusesShouldMapToStableCodes() {
        assertEquals(AiErrorCodes.AI_DOCUMENT_UNREADABLE, codeOf(400, "{}"));
        assertEquals(AiErrorCodes.AI_DOCUMENT_UNREADABLE, codeOf(415, "{}"));
        assertEquals(AiErrorCodes.AI_DOCUMENT_UNREADABLE, codeOf(422, "{}"));
        assertEquals(AiErrorCodes.AI_NOT_CONFIGURED, codeOf(401, "{}"));
        assertEquals(AiErrorCodes.AI_NOT_CONFIGURED, codeOf(403, "{}"));
        assertEquals(AiErrorCodes.AI_UNAVAILABLE, codeOf(500, "{}"));
        assertEquals(AiErrorCodes.AI_UNAVAILABLE, codeOf(503, ""));
    }

    @Test
    void unusableAnswersShouldBeInvalidOutput() {
        assertEquals(AiErrorCodes.AI_OUTPUT_INVALID, codeOf(200, "not json"));
        assertEquals(AiErrorCodes.AI_OUTPUT_INVALID, codeOf(200, "[]"));
        assertEquals(AiErrorCodes.AI_OUTPUT_INVALID, codeOf(200, """
                {"overallConfidence": 0.9, "damages": []}
                """));
        assertEquals(AiErrorCodes.AI_OUTPUT_INVALID, codeOf(200, """
                {"modelVersion": "   ", "damages": []}
                """));
    }

    @Test
    void missingUrlShouldBeNotConfigured() {
        HttpInspectionVisionModelAdapter unconfigured = new HttpInspectionVisionModelAdapter(
                objectMapper, Optional.empty(), Optional.empty(), Duration.ofSeconds(2));

        InspectionVisionModelUnavailableException exception = assertThrows(InspectionVisionModelUnavailableException.class,
                () -> unconfigured.analyze(List.of(new InspectionVisionModelPhoto("FRONT", "AQID"))));

        assertEquals(AiErrorCodes.AI_NOT_CONFIGURED, exception.getCode());
    }

    @Test
    void requestBodyShouldCarryOnlyTheSlotsAndTheImages() {
        JsonNode body = readTree(adapter.requestBody(List.of(
                new InspectionVisionModelPhoto("FRONT", "AQID"),
                new InspectionVisionModelPhoto("DASHBOARD_ODOMETER", "BAUG"))));

        assertEquals(1, body.size());
        JsonNode photos = body.path("photos");
        assertEquals(2, photos.size());
        assertEquals("FRONT", photos.get(0).path("slot").asText());
        assertEquals("image/jpeg", photos.get(0).path("mimeType").asText());
        assertEquals("AQID", photos.get(0).path("imageBase64").asText());
        assertEquals(3, photos.get(0).size());
        assertEquals("DASHBOARD_ODOMETER", photos.get(1).path("slot").asText());
    }

    @Test
    void theStubShouldAnswerNothingWithConfidenceZero() {
        StubInspectionVisionModelAdapter stub = new StubInspectionVisionModelAdapter(objectMapper);

        InspectionVisionModelAnswer answer = stub.analyze(List.of(new InspectionVisionModelPhoto("FRONT", "AQID")));
        JsonNode body = readTree(answer.body());

        assertEquals("stub", stub.providerName());
        assertEquals("stub-1", answer.modelVersion());
        assertEquals(0.0, body.path("overallConfidence").asDouble(), 0.0001);
        assertEquals(0, body.path("damages").size());
        assertEquals(true, body.path("odometer").isNull());
        assertEquals(true, body.path("vin").isNull());
    }

    private JsonNode readTree(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private String codeOf(int status, String body) {
        return assertThrows(InspectionVisionModelUnavailableException.class, () -> adapter.parse(status, body, 1L)).getCode();
    }
}
