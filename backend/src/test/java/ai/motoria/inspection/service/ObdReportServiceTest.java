package ai.motoria.inspection.service;

import ai.motoria.common.port.ObdProtocol;
import ai.motoria.common.port.ObdReportReaderPort;
import ai.motoria.inspection.domain.MatchResult;
import ai.motoria.inspection.domain.ObdCodeOrigin;
import ai.motoria.inspection.domain.ObdReading;
import ai.motoria.inspection.integration.ObdReportTextExtractor;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-lectura-obd: rules first, the AI reading only for images or when the rules find nothing. */
class ObdReportServiceTest {

    private static final ObdVehicle VEHICLE = new ObdVehicle("Marca Demo", "Modelo", 2015, "MARCA-DEMO", "ABC123",
            "9ZZMTRA12PC000184", 84000);

    private static ObdReportService service() {
        ObdReportService service = new ObdReportService();
        service.readerPort = mock(ObdReportReaderPort.class);
        service.resolver = mock(DtcResolver.class);
        service.settings = new ObdSettings();
        when(service.resolver.knownObd1Codes(any())).thenReturn(Set.of());
        when(service.readerPort.read(any())).thenReturn(new ObdReportReaderPort.ObdReading(true, null, null,
                List.of(new ObdReportReaderPort.Code("P0301", "ACTIVE", "Misfire")), null, null));
        return service;
    }

    private static ObdReportTextExtractor.Extracted text(String value) {
        return new ObdReportTextExtractor.Extracted(value.getBytes(StandardCharsets.UTF_8), "text/plain", value, "txt");
    }

    @Test
    void rulesFindCodesAndTheAiIsNotAsked() {
        ObdReportService service = service();

        ObdReading reading = service.read(UUID.randomUUID(), text("P0420 pendiente"), ObdProtocol.OBD_II, VEHICLE, true);

        assertEquals(ObdCodeOrigin.RULES, reading.codes().get(0).origin());
        assertFalse(reading.aiUsed());
        verify(service.readerPort, never()).read(any());
    }

    @Test
    void textWithoutCodesAsksTheAi() {
        ObdReportService service = service();

        ObdReading reading = service.read(UUID.randomUUID(), text("misfire on cylinder one"), ObdProtocol.OBD_II, VEHICLE,
                true);

        assertTrue(reading.aiUsed());
        assertEquals(ObdCodeOrigin.AI, reading.codes().get(0).origin());
    }

    @Test
    void aiFallbackCanBeTurnedOff() {
        ObdReportService service = service();
        service.settings.aiFallback = false;

        ObdReading reading = service.read(UUID.randomUUID(), text("nada"), ObdProtocol.OBD_II, VEHICLE, true);

        assertTrue(reading.codes().isEmpty());
        verify(service.readerPort, never()).read(any());
    }

    @Test
    void photoAlwaysGoesToTheAi() {
        ObdReportService service = service();
        ObdReportTextExtractor.Extracted photo = new ObdReportTextExtractor.Extracted(new byte[] {1}, "image/png", null,
                "png", List.of("AQ=="));

        ObdReading reading = service.read(UUID.randomUUID(), photo, ObdProtocol.OBD_II, VEHICLE, true);

        assertEquals("P0301", reading.codes().get(0).code());
        assertEquals(ObdCodeOrigin.AI, reading.codes().get(0).origin());
    }

    @Test
    void vinKmAndMakeHelpers() {
        assertEquals(MatchResult.MATCH, ObdReportService.vinMatch("9ZZMTRA12PC000184", "9zz-mtra12pc000184"));
        assertEquals(MatchResult.MISMATCH, ObdReportService.vinMatch("9ZZMTRA12PC000184", "9ZZMTRB34RC000527"));
        assertNull(ObdReportService.vinMatch(null, "9ZZMTRA12PC000184"));
        assertEquals(MatchResult.MATCH, ObdReportService.kmMatch(84500, 84000, 1000));
        assertEquals(MatchResult.MISMATCH, ObdReportService.kmMatch(90000, 84000, 1000));
        assertEquals("MARCA-DEMO-ESPANOLA", ObdReportService.makeCodeOf(" Marca demo española "));
        assertNull(ObdReportService.makeCodeOf("  "));
    }
}
