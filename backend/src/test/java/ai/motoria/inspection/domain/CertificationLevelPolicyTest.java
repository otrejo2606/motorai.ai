package ai.motoria.inspection.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Level rules (inspeccion-ia "Niveles de certificacion con decision humana", F2 design D6).
 */
class CertificationLevelPolicyTest {

    private static final List<CertificationLevelPolicy.ChecklistLine> COMPLETE_PASS = List.of(
            new CertificationLevelPolicy.ChecklistLine(true, FailEffect.CAP_LEVEL, ChecklistOutcome.PASS),
            new CertificationLevelPolicy.ChecklistLine(true, FailEffect.NONE, ChecklistOutcome.ATTENTION),
            new CertificationLevelPolicy.ChecklistLine(false, FailEffect.NONE, null));

    @Test
    void remoteInspectionShouldStayAtAiInspected() {
        assertEquals(InspectionLevel.AI_INSPECTED, CertificationLevelPolicy.maxLevel(
                input(InspectionMode.REMOTE, false, false, List.of(), 0, false, false)));
    }

    @Test
    void partnerWithoutSealShouldStayAtAiInspected() {
        assertEquals(InspectionLevel.AI_INSPECTED, CertificationLevelPolicy.maxLevel(
                input(InspectionMode.PARTNER, false, true, COMPLETE_PASS, 0, false, false)));
    }

    @Test
    void partnerWithSealAndCleanChecklistShouldReachMotoriaCertified() {
        assertEquals(InspectionLevel.MOTORIA_CERTIFIED, CertificationLevelPolicy.maxLevel(
                input(InspectionMode.PARTNER, true, true, COMPLETE_PASS, 0, false, false)));
    }

    @Test
    void activeObdCodesShouldCapAtPartnerInspected() {
        assertEquals(InspectionLevel.PARTNER_INSPECTED, CertificationLevelPolicy.maxLevel(
                input(InspectionMode.PARTNER, true, true, COMPLETE_PASS, 2, false, false)));
    }

    @Test
    void cappingFailureShouldCapAtPartnerInspected() {
        List<CertificationLevelPolicy.ChecklistLine> failed = List.of(
                new CertificationLevelPolicy.ChecklistLine(true, FailEffect.CAP_LEVEL, ChecklistOutcome.FAIL));
        assertEquals(InspectionLevel.PARTNER_INSPECTED, CertificationLevelPolicy.maxLevel(
                input(InspectionMode.PARTNER, true, true, failed, 0, false, false)));
    }

    @Test
    void structuralDamageShouldCapAtPartnerInspected() {
        assertEquals(InspectionLevel.PARTNER_INSPECTED, CertificationLevelPolicy.maxLevel(
                input(InspectionMode.PARTNER, true, true, COMPLETE_PASS, 0, true, false)));
    }

    @Test
    void blockingAlertShouldLeaveTheVehicleNotCertified() {
        assertEquals(InspectionLevel.NOT_CERTIFIED, CertificationLevelPolicy.maxLevel(
                input(InspectionMode.PARTNER, true, true, COMPLETE_PASS, 0, false, true)));
    }

    @Test
    void missingRequiredItemShouldRaiseChecklistIncomplete() {
        List<CertificationLevelPolicy.ChecklistLine> incomplete = List.of(
                new CertificationLevelPolicy.ChecklistLine(true, FailEffect.CAP_LEVEL, ChecklistOutcome.NOT_CHECKED));
        CertificationLevelPolicy.Input input = input(InspectionMode.PARTNER, true, true, incomplete, 1, false, false);

        List<AlertCode> codes = CertificationLevelPolicy.checklistAlerts(input).stream().map(AlertDraft::code).toList();

        assertEquals(List.of(AlertCode.CHECKLIST_INCOMPLETE, AlertCode.OBD_ACTIVE_CODES), codes);
        assertEquals(InspectionLevel.PARTNER_INSPECTED, CertificationLevelPolicy.maxLevel(input));
    }

    @Test
    void reviewReasonsShouldIncludeTheDefaultAndHighAlertsOnly() {
        List<String> reasons = CertificationLevelPolicy.reviewReasons(true,
                List.of(AlertCode.COLOR_MISMATCH, AlertCode.VIN_MISMATCH, AlertCode.LOW_CONFIDENCE));

        assertEquals(List.of(CertificationLevelPolicy.MANUAL_REVIEW_DEFAULT, "VIN_MISMATCH", "LOW_CONFIDENCE"), reasons);
    }

    @Test
    void noAlertAndNoDefaultReviewShouldAllowAutomaticClose() {
        assertTrue(CertificationLevelPolicy.reviewReasons(false, List.of(AlertCode.PHOTO_METADATA_MISSING)).isEmpty());
    }

    @Test
    void levelAboveTheMaximumShouldBeRefusedByTheInspection() {
        Inspection inspection = Inspection.open(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(), "CR", "ABC123", InspectionMode.REMOTE, 10_000, null, null,
                java.time.Instant.now());
        inspection.recordAiAnalysis(java.util.UUID.randomUUID(), "stub", "stub-model", "v1", 0.0, java.time.Instant.now());
        inspection.applyEvaluation(InspectionLevel.AI_INSPECTED, List.of("MANUAL_REVIEW_DEFAULT"), false);
        inspection.sendToReview();

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> inspection.approve(InspectionLevel.MOTORIA_CERTIFIED, "analyst", null, java.time.Instant.now()));
        inspection.approve(InspectionLevel.AI_INSPECTED, "analyst", "ok", java.time.Instant.now());
        assertEquals(InspectionStatus.COMPLETED, inspection.getStatus());
        assertEquals(InspectionLevel.AI_INSPECTED, inspection.getFinalLevel());
    }

    private static CertificationLevelPolicy.Input input(InspectionMode mode, boolean seal, boolean mechanical,
                                                        List<CertificationLevelPolicy.ChecklistLine> checklist,
                                                        int obd, boolean structural, boolean blocking) {
        return new CertificationLevelPolicy.Input(mode, seal, mechanical, checklist, obd, 0, structural, blocking);
    }
}
