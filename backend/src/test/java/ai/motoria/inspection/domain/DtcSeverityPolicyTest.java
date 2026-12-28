package ai.motoria.inspection.domain;

import ai.motoria.common.port.ObdProtocol;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-obd: Motoria's own severity rules. */
class DtcSeverityPolicyTest {

    private static DtcSeverity severity(String code, ObdCodeStatus status) {
        return DtcSeverityPolicy.evaluate(code, status, null, false, DtcSeverity.MEDIUM).severity();
    }

    @Test
    void prefixRules() {
        assertEquals(DtcSeverity.HIGH, severity("P0301", ObdCodeStatus.ACTIVE));
        assertEquals(DtcSeverity.HIGH, severity("C0110", ObdCodeStatus.ACTIVE));
        assertEquals(DtcSeverity.CRITICAL, severity("B0012", ObdCodeStatus.ACTIVE));
        assertEquals(DtcSeverity.MEDIUM, severity("U0140", ObdCodeStatus.ACTIVE));
        assertEquals(DtcSeverity.MEDIUM, severity("P0420", ObdCodeStatus.ACTIVE));
    }

    @Test
    void catalogSeverityWinsOverTheRules() {
        DtcSeverityPolicy.Result result = DtcSeverityPolicy.evaluate("P0301", ObdCodeStatus.ACTIVE, DtcSeverity.LOW, true,
                DtcSeverity.MEDIUM);

        assertEquals(DtcSeverity.LOW, result.severity());
        assertEquals(DtcSeverityPolicy.RULE_CATALOG, result.rule());
    }

    @Test
    void manufacturerCodeWithoutCatalogIsMedium() {
        DtcSeverityPolicy.Result result = DtcSeverityPolicy.evaluate("P1234", ObdCodeStatus.ACTIVE, null, false,
                DtcSeverity.LOW);

        assertEquals(DtcSeverity.MEDIUM, result.severity());
        assertEquals(DtcSeverityPolicy.RULE_MANUFACTURER, result.rule());
        assertEquals(DtcSeverity.MEDIUM, DtcSeverityPolicy.evaluate("21", ObdCodeStatus.ACTIVE, null, false, DtcSeverity.LOW).severity());
    }

    @Test
    void pendingIsAtMostLowAndHistoryIsInformative() {
        assertEquals(DtcSeverity.LOW, severity("B0001", ObdCodeStatus.PENDING));
        assertEquals(DtcSeverity.INFO, severity("P0301", ObdCodeStatus.HISTORY));
        assertEquals(DtcSeverity.CRITICAL, severity("B0001", ObdCodeStatus.UNKNOWN));
    }

    @Test
    void criticalityFollowsTheThresholdAndTheState() {
        assertTrue(ObdCriticality.critical(ObdCodeStatus.ACTIVE, DtcSeverity.CRITICAL, DtcSeverity.CRITICAL));
        assertTrue(ObdCriticality.critical(ObdCodeStatus.UNKNOWN, DtcSeverity.CRITICAL, DtcSeverity.CRITICAL));
        assertFalse(ObdCriticality.critical(ObdCodeStatus.ACTIVE, DtcSeverity.HIGH, DtcSeverity.CRITICAL));
        assertTrue(ObdCriticality.critical(ObdCodeStatus.ACTIVE, DtcSeverity.HIGH, DtcSeverity.HIGH));
        assertTrue(ObdCriticality.observation(ObdCodeStatus.ACTIVE, DtcSeverity.HIGH, DtcSeverity.CRITICAL));
        assertFalse(ObdCriticality.observation(ObdCodeStatus.ACTIVE, DtcSeverity.INFO, DtcSeverity.CRITICAL));
        assertFalse(ObdCriticality.observation(ObdCodeStatus.PENDING, DtcSeverity.LOW, DtcSeverity.CRITICAL));
    }

    @Test
    void codeFormats() {
        assertEquals(Optional.of("P0301"), DtcCode.normalize(ObdProtocol.OBD_II, "p0-301"));
        assertTrue(DtcCode.normalize(ObdProtocol.OBD_II, "P4301").isEmpty());
        assertEquals(Optional.of("21"), DtcCode.normalize(ObdProtocol.OBD_I, "21"));
        assertTrue(DtcCode.normalize(ObdProtocol.OBD_I, "1").isEmpty());
        assertTrue(DtcCode.isManufacturerSpecific("P1300"));
        assertFalse(DtcCode.isManufacturerSpecific("P0300"));
        assertFalse(DtcCode.isManufacturerSpecific("U0100"));
        assertTrue(DtcCode.isManufacturerSpecific("B1A00"));
        assertEquals(DtcSystem.CHASSIS, DtcCode.system("C0035"));
        assertNull(DtcCode.system("12"));
    }
}
