package ai.motoria.ai.service;

import ai.motoria.ai.integration.StubLlmAdapter;
import ai.motoria.common.port.ObdProtocol;
import ai.motoria.common.port.ObdReportReaderPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-lectura-obd: AI reading of a photo or a scanned report through the stub (never an external host). */
class ObdReportReadingServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private ObdReportReadingService service() {
        ObdReportReadingService service = new ObdReportReadingService();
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
    void photoGivesTheStubSampleAndIsRecorded() {
        ObdReportReadingService service = service();

        ObdReportReaderPort.ObdReading reading = service.read(new ObdReportReaderPort.Request(UUID.randomUUID(),
                ObdProtocol.OBD_II, null, List.of("iVBORw0KGgo=")));

        assertTrue(reading.ok());
        assertEquals(List.of("P0301", "P0420"), reading.codes().stream().map(ObdReportReaderPort.Code::code).toList());
        verify(service.recorder).save(any());
    }

    @Test
    void textWithoutCodesGivesNoCodes() {
        ObdReportReaderPort.ObdReading reading = service().read(new ObdReportReaderPort.Request(UUID.randomUUID(),
                ObdProtocol.OBD_II, "texto sin codigos", List.of()));

        assertTrue(reading.ok());
        assertTrue(reading.codes().isEmpty());
    }

    @Test
    void answerShapeIsChecked() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> ObdReportReadingService.parse(objectMapper.readTree("{\"x\":1}"), null));

        ObdReportReaderPort.ObdReading reading = ObdReportReadingService.parse(objectMapper.readTree("""
                {"codes":[{"code":"P0301","status":"ACTIVE","scannerDescription":"%s"},{"code":5},{"status":"ACTIVE"}],
                 "vin":"9ZZMTRA12PC000184XXXX","odometerKm":-3}
                """.formatted("a".repeat(400))), null);
        assertEquals(1, reading.codes().size());
        assertEquals(ObdReportReadingService.MAX_TEXT, reading.codes().get(0).scannerDescription().length());
        assertEquals(17, reading.vin().length());
        assertNull(reading.odometerKm());
    }
}
