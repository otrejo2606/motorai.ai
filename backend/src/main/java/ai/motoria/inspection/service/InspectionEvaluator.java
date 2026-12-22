package ai.motoria.inspection.service;

import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.inspection.domain.AlertCode;
import ai.motoria.inspection.domain.AlertDraft;
import ai.motoria.inspection.domain.CertificationLevelPolicy;
import ai.motoria.inspection.domain.ChecklistItem;
import ai.motoria.inspection.domain.ChecklistOutcome;
import ai.motoria.inspection.domain.ChecklistResult;
import ai.motoria.inspection.domain.ConsistencyPolicy;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.DamageSeverity;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionAlert;
import ai.motoria.inspection.domain.InspectionLevel;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.domain.InspectionPhoto;
import ai.motoria.inspection.domain.MatchResult;
import ai.motoria.inspection.domain.OdometerPolicy;
import ai.motoria.inspection.domain.PhotoSource;
import ai.motoria.inspection.repository.ChecklistItemRepository;
import ai.motoria.inspection.repository.ChecklistResultRepository;
import ai.motoria.inspection.repository.DamageFindingRepository;
import ai.motoria.inspection.repository.InspectionAlertRepository;
import ai.motoria.inspection.repository.InspectionPhotoRepository;
import ai.motoria.inspection.repository.ObdCodeRepository;
import ai.motoria.inspection.repository.OdometerReadingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Re-runs the inspection rules over the stored data (F2 design D6) after the analysis and after every analyst
 * correction: odometer, consistency with the registry, structural damage, capture location and checklist. Alerts of
 * these rules are synchronized (new ones raised, open ones that no longer apply removed); alerts decided by the analyst
 * and alerts of the analysis itself (photos, model) are never touched. Callers run inside a transaction.
 */
@ApplicationScoped
public class InspectionEvaluator {

    /**
     * Codes recomputed from stored data; the other codes come from the analysis and stay as raised.
     */
    static final Set<AlertCode> RULE_CODES = EnumSet.of(
            AlertCode.ODOMETER_UNREADABLE, AlertCode.ODOMETER_ROLLBACK, AlertCode.ODOMETER_BELOW_DECLARED_HISTORY,
            AlertCode.ODOMETER_DECLARED_MISMATCH, AlertCode.VIN_MISMATCH, AlertCode.VIN_UNREADABLE,
            AlertCode.PLATE_MISMATCH, AlertCode.COLOR_MISMATCH, AlertCode.STRUCTURAL_DAMAGE,
            AlertCode.CAPTURE_OUTSIDE_PARTNER, AlertCode.CAPTURE_LOCATION_MISSING, AlertCode.OBD_ACTIVE_CODES,
            AlertCode.CHECKLIST_FAILED, AlertCode.CHECKLIST_INCOMPLETE);

    static final String VIN = "VIN";
    static final String COLOR = "COLOR";

    @Inject
    InspectionPhotoRepository photoRepository;

    @Inject
    DamageFindingRepository findingRepository;

    @Inject
    InspectionAlertRepository alertRepository;

    @Inject
    OdometerReadingRepository odometerRepository;

    @Inject
    ChecklistItemRepository checklistItemRepository;

    @Inject
    ChecklistResultRepository checklistResultRepository;

    @Inject
    ObdCodeRepository obdCodeRepository;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    InspectionSettings settings;

    /**
     * @return true when the case needs the analyst
     */
    public boolean evaluate(Inspection inspection) {
        Optional<VehicleSnapshot> vehicle = vehicleRegistryPort.findVehicle(inspection.getVehicleId());
        List<AlertDraft> drafts = new ArrayList<>();

        drafts.addAll(odometerAlerts(inspection));
        drafts.addAll(consistencyAlerts(inspection, vehicle));

        List<DamageFinding> findings = findingRepository.listByInspection(inspection.getId());
        boolean structural = findings.stream()
                .anyMatch(finding -> finding.counts() && finding.getSeverity() == DamageSeverity.STRUCTURAL);
        if (structural) {
            drafts.add(AlertDraft.of(AlertCode.STRUCTURAL_DAMAGE));
        }

        List<InspectionPhoto> photos = photoRepository.listByInspection(inspection.getId());
        if (inspection.getMode() == InspectionMode.PARTNER) {
            for (InspectionPhoto photo : photos) {
                if (photo.getSource() != PhotoSource.PARTNER_CAPTURE) {
                    continue;
                }
                if (!photo.hasLocation()) {
                    drafts.add(AlertDraft.of(AlertCode.CAPTURE_LOCATION_MISSING, photo.getSlot()));
                } else if (photo.isOutsideGeofence()) {
                    drafts.add(AlertDraft.of(AlertCode.CAPTURE_OUTSIDE_PARTNER, photo.getSlot()));
                }
            }
        }

        CertificationLevelPolicy.Input levelInput = levelInput(inspection, photos, structural, false);
        drafts.addAll(CertificationLevelPolicy.checklistAlerts(levelInput));

        List<InspectionAlert> alerts = synchronize(inspection, drafts);
        List<InspectionAlert> counting = alerts.stream().filter(InspectionAlert::counts).toList();
        boolean blocking = counting.stream().anyMatch(alert -> alert.getCode().blocking());
        boolean seal = partnerSeal(inspection, photos, counting);

        InspectionLevel maxLevel = CertificationLevelPolicy.maxLevel(levelInput(inspection, photos, structural, blocking)
                .withSeal(seal));
        List<String> reasons = CertificationLevelPolicy.reviewReasons(settings.manualReviewDefault(),
                counting.stream().map(InspectionAlert::getCode).toList());
        inspection.applyEvaluation(maxLevel, reasons, seal);
        return !reasons.isEmpty();
    }

    private List<AlertDraft> odometerAlerts(Inspection inspection) {
        OdometerPolicy.Input input = new OdometerPolicy.Input(
                inspection.getOdometerKm(),
                inspection.getOdometerConfidence() == null ? null : inspection.getOdometerConfidence().doubleValue(),
                inspection.getDeclaredMileage(),
                odometerRepository.maxConfirmed(inspection.getCountryCode(), inspection.getPlate(), inspection.getId())
                        .orElse(null),
                odometerRepository.maxDeclared(inspection.getCountryCode(), inspection.getPlate(), inspection.getId())
                        .orElse(null));
        return OdometerPolicy.evaluate(input, settings.odometer()).alerts();
    }

    private List<AlertDraft> consistencyAlerts(Inspection inspection, Optional<VehicleSnapshot> vehicle) {
        List<AlertDraft> drafts = new ArrayList<>();
        String registryVin = vehicle.flatMap(snapshot -> snapshot.attribute(VIN)).orElse(null);
        String registryColor = vehicle.flatMap(snapshot -> snapshot.attribute(COLOR)).orElse(null);

        MatchResult vin = ConsistencyPolicy.compareIdentifier(inspection.getVinObserved(),
                confidence(inspection.getVinConfidence()), registryVin, settings.vinMinConfidence());
        MatchResult plate = ConsistencyPolicy.compareIdentifier(inspection.getPlateObserved(),
                confidence(inspection.getPlateConfidence()), inspection.getPlate(), settings.vinMinConfidence());
        MatchResult color = ConsistencyPolicy.compareColor(inspection.getColorObserved(),
                confidence(inspection.getColorConfidence()), registryColor, settings.colorMinConfidence());
        inspection.recordVin(inspection.getVinObserved(), confidence(inspection.getVinConfidence()), vin);
        inspection.recordPlate(inspection.getPlateObserved(), confidence(inspection.getPlateConfidence()), plate);
        inspection.recordColor(inspection.getColorObserved(), confidence(inspection.getColorConfidence()), color);

        if (vin == MatchResult.MISMATCH) {
            drafts.add(AlertDraft.of(AlertCode.VIN_MISMATCH));
            vehicleRegistryPort.recordObservedDiscrepancy(inspection.getVehicleId(), inspection.getId(), VIN,
                    registryVin, inspection.getVinObserved());
        } else if (vin == MatchResult.UNREADABLE) {
            drafts.add(AlertDraft.of(AlertCode.VIN_UNREADABLE));
        }
        if (plate == MatchResult.MISMATCH) {
            drafts.add(AlertDraft.of(AlertCode.PLATE_MISMATCH));
        }
        if (color == MatchResult.MISMATCH) {
            drafts.add(AlertDraft.of(AlertCode.COLOR_MISMATCH));
            vehicleRegistryPort.recordObservedDiscrepancy(inspection.getVehicleId(), inspection.getId(), COLOR,
                    registryColor, inspection.getColorObserved());
        }
        return drafts;
    }

    /**
     * Raises the new rule alerts and removes the open rule alerts that no longer apply. Returns all alerts.
     */
    List<InspectionAlert> synchronize(Inspection inspection, List<AlertDraft> drafts) {
        List<InspectionAlert> existing = new ArrayList<>(alertRepository.listByInspection(inspection.getId()));
        List<InspectionAlert> result = new ArrayList<>();
        for (InspectionAlert alert : existing) {
            boolean stillApplies = drafts.stream().anyMatch(alert::sameAs);
            if (RULE_CODES.contains(alert.getCode()) && alert.isOpen() && !stillApplies) {
                alertRepository.delete(alert);
            } else {
                result.add(alert);
            }
        }
        for (AlertDraft draft : drafts) {
            boolean known = existing.stream().anyMatch(alert -> alert.sameAs(draft));
            boolean duplicated = result.stream().anyMatch(alert -> alert.sameAs(draft));
            if (!known && !duplicated) {
                InspectionAlert alert = InspectionAlert.raise(inspection.getId(), draft);
                alertRepository.persist(alert);
                result.add(alert);
            }
        }
        return result;
    }

    /**
     * Removes the open alerts of the given codes (a new analysis replaces the model alerts of the previous one).
     */
    public void clearOpen(Inspection inspection, Set<AlertCode> codes) {
        for (InspectionAlert alert : alertRepository.listByInspection(inspection.getId())) {
            if (alert.isOpen() && codes.contains(alert.getCode())) {
                alertRepository.delete(alert);
            }
        }
    }

    /**
     * Raises alerts of the analysis (photos, model) that are not raised yet.
     */
    public void raise(Inspection inspection, List<AlertDraft> drafts) {
        List<InspectionAlert> existing = alertRepository.listByInspection(inspection.getId());
        for (AlertDraft draft : drafts) {
            if (existing.stream().noneMatch(alert -> alert.sameAs(draft))) {
                alertRepository.persist(InspectionAlert.raise(inspection.getId(), draft));
            }
        }
    }

    private CertificationLevelPolicy.Input levelInput(Inspection inspection, List<InspectionPhoto> photos,
                                                      boolean structural, boolean blocking) {
        List<ChecklistResult> results = checklistResultRepository.listByInspection(inspection.getId());
        Map<String, ChecklistResult> byCode = results.stream()
                .collect(Collectors.toMap(ChecklistResult::getItemCode, Function.identity(), (first, second) -> first));
        List<CertificationLevelPolicy.ChecklistLine> lines = new ArrayList<>();
        for (ChecklistItem item : checklistItemRepository.listActive(inspection.getCountryCode())) {
            ChecklistResult result = byCode.get(item.getCode());
            ChecklistOutcome outcome = result == null ? null : result.getResult();
            lines.add(new CertificationLevelPolicy.ChecklistLine(item.isRequired(), item.getFailEffect(), outcome));
        }
        // The mechanical check counts as performed when the partner operator recorded it (only partners that offer
        // the service can record it).
        boolean performed = !results.isEmpty();
        // add-lectura-obd: pending and history codes do not count; an unknown state counts as active.
        int activeObd = (int) obdCodeRepository.listByInspection(inspection.getId()).stream()
                .filter(code -> code.getStatus().countsAsActive())
                .count();
        return new CertificationLevelPolicy.Input(
                inspection.getMode(),
                inspection.getMode() == InspectionMode.PARTNER && !photos.isEmpty(),
                performed,
                lines,
                activeObd,
                settings.obdMaxActiveForCertified(),
                structural,
                blocking);
    }

    /**
     * The partner seal needs every photo captured at the partner, with location, and no capture alert that counts.
     */
    static boolean partnerSeal(Inspection inspection, List<InspectionPhoto> photos, List<InspectionAlert> counting) {
        if (inspection.getMode() != InspectionMode.PARTNER || photos.isEmpty()) {
            return false;
        }
        boolean allCaptured = photos.stream().allMatch(photo -> photo.getSource() == PhotoSource.PARTNER_CAPTURE);
        boolean captureAlert = counting.stream().anyMatch(alert -> alert.getCode() == AlertCode.CAPTURE_OUTSIDE_PARTNER
                || alert.getCode() == AlertCode.CAPTURE_LOCATION_MISSING);
        return allCaptured && !captureAlert;
    }

    private static Double confidence(java.math.BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }
}
