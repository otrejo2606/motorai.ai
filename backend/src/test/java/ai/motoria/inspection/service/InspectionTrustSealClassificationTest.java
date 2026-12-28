package ai.motoria.inspection.service;

import ai.motoria.inspection.domain.AlertCode;
import ai.motoria.inspection.domain.AlertDraft;
import ai.motoria.inspection.domain.AlertSeverity;
import ai.motoria.inspection.domain.AlertStatus;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.DamageSeverity;
import ai.motoria.inspection.domain.DamageType;
import ai.motoria.inspection.domain.InspectionAlert;
import ai.motoria.inspection.domain.SealFindingPolicy;
import ai.motoria.inspection.domain.VehiclePanel;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-sello-trust-verified D4: HIGH alerts, fraud signals, blocking alerts and severe or structural damages are critical;
 * the rest are minor observations; dismissed ones do not count.
 */
class InspectionTrustSealClassificationTest {

    private final UUID inspectionId = UUID.randomUUID();

    @Test
    void criticalCriteria() {
        assertTrue(SealFindingPolicy.isCritical(AlertCode.VIN_MISMATCH, AlertCode.VIN_MISMATCH.severity()));
        assertTrue(SealFindingPolicy.isCritical(AlertCode.STRUCTURAL_DAMAGE, AlertSeverity.HIGH));
        assertTrue(SealFindingPolicy.isCritical(AlertCode.ODOMETER_ROLLBACK, AlertSeverity.MEDIUM));
        assertFalse(SealFindingPolicy.isCritical(AlertCode.COLOR_MISMATCH, AlertSeverity.MEDIUM));
        assertTrue(SealFindingPolicy.isCritical(DamageSeverity.STRUCTURAL));
        assertTrue(SealFindingPolicy.isCritical(DamageSeverity.SEVERE));
        assertFalse(SealFindingPolicy.isCritical(DamageSeverity.MODERATE));
    }

    @Test
    void alertsAndDamagesAreSplitIntoCriticalAndObservations() {
        InspectionAlert rollback = InspectionAlert.raise(inspectionId, AlertDraft.of(AlertCode.ODOMETER_ROLLBACK));
        InspectionAlert color = InspectionAlert.raise(inspectionId, AlertDraft.of(AlertCode.COLOR_MISMATCH));
        InspectionAlert dismissed = InspectionAlert.raise(inspectionId, AlertDraft.of(AlertCode.PLATE_MISMATCH));
        dismissed.resolve(AlertStatus.DISMISSED, "Placa correcta en la foto", "analyst", Instant.now());
        DamageFinding scratch = DamageFinding.fromAi(inspectionId, VehiclePanel.HOOD, DamageType.SCRATCH,
                DamageSeverity.MINOR, "FRONT", 0.1, 0.1, 0.2, 0.2, 0.9, null);
        DamageFinding structural = DamageFinding.fromAi(inspectionId, VehiclePanel.ROOF, DamageType.DENT,
                DamageSeverity.STRUCTURAL, "LEFT", 0.1, 0.1, 0.2, 0.2, 0.9, null);
        List<String> critical = new ArrayList<>();
        List<String> observations = new ArrayList<>();

        InspectionTrustSealPortAdapter.classify(List.of(rollback, color, dismissed), List.of(scratch, structural),
                critical, observations);

        assertEquals(List.of("ALERT_ODOMETER_ROLLBACK", "DAMAGE_STRUCTURAL"), critical);
        assertEquals(List.of("ALERT_COLOR_MISMATCH", "DAMAGE_MINOR"), observations);
    }
}
