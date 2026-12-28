package ai.motoria.inspection.service;

import ai.motoria.common.port.TrustSealEvidencePort.SuspensionSignals;
import ai.motoria.inspection.domain.AlertCode;
import ai.motoria.inspection.domain.AlertDraft;
import ai.motoria.inspection.domain.AlertStatus;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.DamageSeverity;
import ai.motoria.inspection.domain.DamageType;
import ai.motoria.inspection.domain.InspectionAlert;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.domain.VehiclePanel;
import ai.motoria.inspection.service.InspectionTrustSealPortAdapter.Done;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-sello-trust-verified D7: the latest inspection of each mode decides the VIN and the critical risks; its damages
 * are compared with the previous inspection of the same mode.
 */
class InspectionSuspensionSignalsTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    private static DamageFinding damage(UUID inspection, VehiclePanel panel, DamageType type, DamageSeverity severity) {
        return DamageFinding.fromAi(inspection, panel, type, severity, "FRONT", 0.1, 0.1, 0.2, 0.2, 0.9, null);
    }

    @Test
    void theWorkshopMarksACriticalMechanicalRisk() {
        Done partner = new Done(UUID.randomUUID(), InspectionMode.PARTNER, NOW);
        InspectionAlert structural = InspectionAlert.raise(partner.id(), AlertDraft.of(AlertCode.STRUCTURAL_DAMAGE));

        SuspensionSignals signals = InspectionTrustSealPortAdapter.signals(List.of(partner),
                Map.of(partner.id(), List.of(structural)), Map.of(), Set.of("BRAKES"));

        assertEquals(List.of("ALERT_STRUCTURAL_DAMAGE", "CHECKLIST_BRAKES"), signals.mechanicalCritical());
        assertEquals(List.of(), signals.otherCritical());
        assertFalse(signals.vinMismatch());
        assertEquals(NOW, signals.latestInspectionAt());
    }

    @Test
    void aVinMismatchCountsUntilTheAnalystDismissesIt() {
        Done remote = new Done(UUID.randomUUID(), InspectionMode.REMOTE, NOW);
        InspectionAlert vin = InspectionAlert.raise(remote.id(), AlertDraft.of(AlertCode.VIN_MISMATCH));

        assertTrue(InspectionTrustSealPortAdapter.signals(List.of(remote), Map.of(remote.id(), List.of(vin)), Map.of(),
                Set.of()).vinMismatch());
        // The VIN code is a reason of its own, not another critical alert.
        assertEquals(List.of(), InspectionTrustSealPortAdapter.signals(List.of(remote), Map.of(remote.id(), List.of(vin)),
                Map.of(), Set.of()).otherCritical());

        vin.resolve(AlertStatus.DISMISSED, "El VIN coincide en la foto del chasis", "analyst", NOW);
        assertFalse(InspectionTrustSealPortAdapter.signals(List.of(remote), Map.of(remote.id(), List.of(vin)), Map.of(),
                Set.of()).vinMismatch());
    }

    @Test
    void onlyTheLatestInspectionOfAModeDecides() {
        Done latest = new Done(UUID.randomUUID(), InspectionMode.REMOTE, NOW);
        Done older = new Done(UUID.randomUUID(), InspectionMode.REMOTE, NOW.minus(Duration.ofDays(40)));
        InspectionAlert oldVin = InspectionAlert.raise(older.id(), AlertDraft.of(AlertCode.VIN_MISMATCH));

        SuspensionSignals signals = InspectionTrustSealPortAdapter.signals(List.of(latest, older),
                Map.of(older.id(), List.of(oldVin)), Map.of(), Set.of());

        assertFalse(signals.vinMismatch());
    }

    @Test
    void aDamageThatThePreviousInspectionOfTheSameModeDidNotHaveIsNew() {
        Done latest = new Done(UUID.randomUUID(), InspectionMode.REMOTE, NOW);
        Done older = new Done(UUID.randomUUID(), InspectionMode.REMOTE, NOW.minus(Duration.ofDays(31)));
        Done partner = new Done(UUID.randomUUID(), InspectionMode.PARTNER, NOW.minus(Duration.ofDays(5)));

        SuspensionSignals signals = InspectionTrustSealPortAdapter.signals(List.of(latest, partner, older), Map.of(),
                Map.of(latest.id(), List.of(damage(latest.id(), VehiclePanel.HOOD, DamageType.SCRATCH, DamageSeverity.MINOR),
                                damage(latest.id(), VehiclePanel.FRONT_RIGHT_DOOR, DamageType.DENT, DamageSeverity.MODERATE)),
                        older.id(), List.of(damage(older.id(), VehiclePanel.HOOD, DamageType.SCRATCH, DamageSeverity.MINOR)),
                        partner.id(), List.of(damage(partner.id(), VehiclePanel.ROOF, DamageType.DENT, DamageSeverity.MINOR))),
                Set.of());

        // The roof dent of the only partner inspection is not new: nothing to compare it with.
        assertEquals(List.of("FRONT_RIGHT_DOOR.DENT"), signals.newDamages());
    }

    @Test
    void withoutInspectionsThereIsNoSignal() {
        assertEquals(SuspensionSignals.NONE, InspectionTrustSealPortAdapter.signals(List.of(), Map.of(), Map.of(), Set.of()));
    }
}
