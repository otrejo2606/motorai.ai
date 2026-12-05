package ai.motoria.inspection.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Maximum certification level and review reasons (F2 design D6). Pure rules: the inspection service gathers the
 * inputs and stores the result.
 */
public final class CertificationLevelPolicy {

    public static final String MANUAL_REVIEW_DEFAULT = "MANUAL_REVIEW_DEFAULT";

    private CertificationLevelPolicy() {
    }

    /**
     * @param result null when the operator did not record the item
     */
    public record ChecklistLine(
            boolean required,
            FailEffect failEffect,
            ChecklistOutcome result) {
    }

    /**
     * @param structuralDamage a STRUCTURAL finding that is not dismissed
     * @param blockingAlert    an alert that blocks certification (VIN or plate mismatch) that is not dismissed
     */
    public record Input(
            InspectionMode mode,
            boolean partnerSeal,
            boolean mechanicalCheckOffered,
            List<ChecklistLine> checklist,
            int activeObdCodes,
            int obdMaxForCertified,
            boolean structuralDamage,
            boolean blockingAlert) {

        public Input withSeal(boolean seal) {
            return new Input(mode, seal, mechanicalCheckOffered, checklist, activeObdCodes, obdMaxForCertified,
                    structuralDamage, blockingAlert);
        }
    }

    public static InspectionLevel maxLevel(Input input) {
        if (input.blockingAlert()) {
            return InspectionLevel.NOT_CERTIFIED;
        }
        if (input.mode() != InspectionMode.PARTNER || !input.partnerSeal()) {
            return InspectionLevel.AI_INSPECTED;
        }
        boolean certified = input.mechanicalCheckOffered()
                && checklistComplete(input.checklist())
                && !hasCappingFailure(input.checklist())
                && input.activeObdCodes() <= Math.max(0, input.obdMaxForCertified())
                && !input.structuralDamage();
        return certified ? InspectionLevel.MOTORIA_CERTIFIED : InspectionLevel.PARTNER_INSPECTED;
    }

    /**
     * CHECKLIST_INCOMPLETE, CHECKLIST_FAILED and OBD_ACTIVE_CODES, only when the partner offers the mechanical check.
     */
    public static List<AlertDraft> checklistAlerts(Input input) {
        List<AlertDraft> alerts = new ArrayList<>();
        if (input.mode() != InspectionMode.PARTNER || !input.mechanicalCheckOffered()) {
            return alerts;
        }
        if (!checklistComplete(input.checklist())) {
            alerts.add(AlertDraft.of(AlertCode.CHECKLIST_INCOMPLETE));
        }
        if (input.checklist().stream().anyMatch(line -> line.result() == ChecklistOutcome.FAIL)) {
            alerts.add(AlertDraft.of(AlertCode.CHECKLIST_FAILED));
        }
        if (input.activeObdCodes() > 0) {
            alerts.add(AlertDraft.of(AlertCode.OBD_ACTIVE_CODES));
        }
        return alerts;
    }

    /**
     * @param countingAlerts alerts that are not dismissed
     */
    public static List<String> reviewReasons(boolean manualReviewDefault, List<AlertCode> countingAlerts) {
        Set<String> reasons = new LinkedHashSet<>();
        if (manualReviewDefault) {
            reasons.add(MANUAL_REVIEW_DEFAULT);
        }
        for (AlertCode code : countingAlerts) {
            if (code.requiresReview() || code.severity() == AlertSeverity.HIGH) {
                reasons.add(code.name());
            }
        }
        return List.copyOf(reasons);
    }

    static boolean checklistComplete(List<ChecklistLine> checklist) {
        if (checklist == null || checklist.isEmpty()) {
            return false;
        }
        return checklist.stream()
                .filter(ChecklistLine::required)
                .allMatch(line -> line.result() != null && line.result() != ChecklistOutcome.NOT_CHECKED);
    }

    static boolean hasCappingFailure(List<ChecklistLine> checklist) {
        return checklist != null && checklist.stream()
                .anyMatch(line -> line.result() == ChecklistOutcome.FAIL && line.failEffect() == FailEffect.CAP_LEVEL);
    }
}
