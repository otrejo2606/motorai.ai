package ai.motoria.inspection.service;

import ai.motoria.common.port.TrustSealEvidencePort.SuspensionSignals;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.service.InspectionTrustSealPortAdapter.Done;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-obd (design D6): a critical OBD code of the partner review is a mechanical risk of the seal. */
class ObdSealSignalsTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    @Test
    void criticalObdCodeOfThePartnerReviewIsMechanical() {
        Done partner = new Done(java.util.UUID.randomUUID(), InspectionMode.PARTNER, NOW);

        SuspensionSignals signals = InspectionTrustSealPortAdapter.signals(List.of(partner), Map.of(), Map.of(), Set.of(),
                Set.of("P0217"));

        assertEquals(List.of("OBD_P0217"), signals.mechanicalCritical());
        assertTrue(signals.otherCritical().isEmpty());
    }

    @Test
    void withoutAPartnerReviewObdCodesDoNotSuspend() {
        Done remote = new Done(java.util.UUID.randomUUID(), InspectionMode.REMOTE, NOW);

        SuspensionSignals signals = InspectionTrustSealPortAdapter.signals(List.of(remote), Map.of(), Map.of(), Set.of(),
                Set.of("P0217"));

        assertTrue(signals.mechanicalCritical().isEmpty());
    }
}
