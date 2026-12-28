package ai.motoria.inspection.domain;

import ai.motoria.common.port.ObdProtocol;
import ai.motoria.common.port.ObdReportReaderPort;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-obd: what the AI proposes passes the same format rules and is marked with its origin. */
class ObdReadingTest {

    private static final ObdReading EMPTY = new ObdReading(List.of(), null, null, false, null, null);

    @Test
    void validAiCodesAreKeptAndInventedOnesDropped() {
        UUID inference = UUID.randomUUID();
        ObdReportReaderPort.ObdReading answer = new ObdReportReaderPort.ObdReading(true, null, inference, List.of(
                new ObdReportReaderPort.Code("p0 301", "active", "Misfire cyl 1"),
                new ObdReportReaderPort.Code("X1234", "ACTIVE", null),
                new ObdReportReaderPort.Code("21", "PENDING", null),
                new ObdReportReaderPort.Code("P0420", "whatever", null)),
                "9ZZ-MTRA12PC000184", 84250);

        ObdReading reading = ObdReading.withAi(EMPTY, answer, ObdProtocol.OBD_II);

        assertEquals(List.of("P0301", "P0420"), reading.codes().stream().map(ObdReading.Code::code).toList());
        assertTrue(reading.codes().stream().allMatch(code -> code.origin() == ObdCodeOrigin.AI));
        assertEquals(ObdCodeStatus.ACTIVE, reading.codes().get(0).status());
        assertEquals(ObdCodeStatus.UNKNOWN, reading.codes().get(1).status());
        assertEquals("Misfire cyl 1", reading.codes().get(0).scannerDescription());
        assertEquals("9ZZMTRA12PC000184", reading.vin());
        assertEquals(84250, reading.odometerKm());
        assertTrue(reading.aiUsed());
        assertEquals(inference, reading.aiInferenceId());
    }

    @Test
    void obd1NumbersFromTheAiOnlyForAnObd1Vehicle() {
        ObdReportReaderPort.ObdReading answer = new ObdReportReaderPort.ObdReading(true, null, null,
                List.of(new ObdReportReaderPort.Code("21", "ACTIVE", null)), "NOT-A-VIN", -5);

        ObdReading reading = ObdReading.withAi(EMPTY, answer, ObdProtocol.OBD_I);

        assertEquals(List.of("21"), reading.codes().stream().map(ObdReading.Code::code).toList());
        assertNull(reading.vin());
        assertNull(reading.odometerKm());
    }

    @Test
    void rulesKeepTheirCodesAndAFailedAiIsReported() {
        ObdReading rules = new ObdReading(List.of(new ObdReading.Code("P0171", null, ObdCodeStatus.ACTIVE, null,
                ObdCodeOrigin.RULES)), "9ZZMTRA12PC000184", 1000, false, null, null);

        ObdReading merged = ObdReading.withAi(rules, new ObdReportReaderPort.ObdReading(true, null, null, List.of(
                new ObdReportReaderPort.Code("P0171", "PENDING", null)), "9ZZMTRB34RC000527", 5), ObdProtocol.OBD_II);
        assertEquals(1, merged.codes().size());
        assertEquals(ObdCodeOrigin.RULES, merged.codes().get(0).origin());
        assertEquals(ObdCodeStatus.ACTIVE, merged.codes().get(0).status());
        assertEquals("9ZZMTRA12PC000184", merged.vin());

        ObdReading failed = ObdReading.withAi(rules, ObdReportReaderPort.ObdReading.failed(null, "AI_TIMEOUT"),
                ObdProtocol.OBD_II);
        assertEquals("AI_TIMEOUT", failed.aiError());
        assertEquals(1, failed.codes().size());
    }
}
