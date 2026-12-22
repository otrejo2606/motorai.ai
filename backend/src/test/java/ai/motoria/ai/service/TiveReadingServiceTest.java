package ai.motoria.ai.service;

import ai.motoria.ai.integration.StubLlmAdapter;
import ai.motoria.common.port.TiveReaderPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-lectura-tive-dekra: AI reading of a photo of the TIVE card through the stub (never an external host). */
class TiveReadingServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private TiveReadingService service() {
        TiveReadingService service = new TiveReadingService();
        service.llmPort = new StubLlmAdapter(objectMapper);
        service.recorder = mock(AiInferenceRecorder.class);
        service.costCalculator = mock(AiCostCalculator.class);
        when(service.costCalculator.cost(any(), any())).thenReturn(BigDecimal.ZERO);
        service.objectMapper = objectMapper;
        service.provider = "stub";
        service.model = "stub-model";
        service.maxOutputTokens = 2000;
        return service;
    }

    @Test
    void photoGivesTheFictitiousSampleCard() {
        TiveReaderPort.TiveReading reading = service().read(new TiveReaderPort.Request(UUID.randomUUID(),
                List.of("iVBORw0KGgo=")));

        assertTrue(reading.ok());
        assertEquals("TVE900", reading.fields().get("plate"));
        assertEquals("marzo 2027", reading.fields().get("validUntil"));
        assertEquals(1, reading.defects().size());
        assertEquals("LEVE", reading.defects().get(0).rating());
        assertEquals("OPACITY", reading.measurements().get(0).kind());
    }

    @Test
    void withoutImagesTheStubReadsNothing() {
        TiveReadingService service = service();

        TiveReaderPort.TiveReading reading = service.read(new TiveReaderPort.Request(UUID.randomUUID(), List.of()));

        assertTrue(reading.ok());
        assertTrue(reading.fields().isEmpty());
        verify(service.recorder).save(any());
    }

    @Test
    void answerWithoutFieldsIsInvalid() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> TiveReadingService.parse(objectMapper.readTree("{\"defects\":[]}"), null));
    }

    @Test
    void unknownFieldsAreIgnoredAndTextsCut() throws Exception {
        TiveReaderPort.TiveReading reading = TiveReadingService.parse(objectMapper.readTree(
                "{\"fields\":{\"plate\":\"ABC123\",\"ownerName\":\"X\",\"modelYear\":2018},"
                        + "\"defects\":[{\"code\":\"8.3\",\"description\":\"" + "x".repeat(400) + "\",\"rating\":\"LEVE\"},{}]}"),
                null);

        assertFalse(reading.fields().containsKey("ownerName"));
        assertEquals("2018", reading.fields().get("modelYear"));
        assertEquals(1, reading.defects().size());
        assertEquals(TiveReadingService.MAX_TEXT, reading.defects().get(0).description().length());
    }
}
