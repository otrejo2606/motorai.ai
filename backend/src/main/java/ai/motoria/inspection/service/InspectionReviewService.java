package ai.motoria.inspection.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.common.port.InspectionVisionPort;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.inspection.domain.AlertCode;
import ai.motoria.inspection.domain.AlertStatus;
import ai.motoria.inspection.domain.ConsistencyPolicy;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionAlert;
import ai.motoria.inspection.domain.InspectionLevel;
import ai.motoria.inspection.domain.InspectionPhoto;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.inspection.domain.OdometerReading;
import ai.motoria.inspection.domain.ReadingSource;
import ai.motoria.inspection.dto.InspectionRequests;
import ai.motoria.inspection.dto.InspectionViews;
import ai.motoria.inspection.event.InspectionEventProducer;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import ai.motoria.inspection.mapper.InspectionMapper;
import ai.motoria.inspection.repository.ChecklistResultRepository;
import ai.motoria.inspection.repository.DamageFindingRepository;
import ai.motoria.inspection.repository.InspectionAlertRepository;
import ai.motoria.inspection.repository.InspectionPhotoRepository;
import ai.motoria.inspection.repository.InspectionRepository;
import ai.motoria.inspection.repository.ObdCodeRepository;
import ai.motoria.inspection.repository.OdometerReadingRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Analyst tray and decision (base requirement "Niveles de certificacion con decision humana", F2 design D1 step 5).
 * Every correction re-runs the rules; the analyst approves a level not above the maximum or rejects with a reason, and
 * the decision is written to the inference record next to the model proposal.
 */
@ApplicationScoped
public class InspectionReviewService {

    static final String DECISION_APPROVED = "APPROVED_AS_PROPOSED";
    static final String DECISION_LEVEL_CHANGED = "LEVEL_CHANGED";
    static final String DECISION_REJECTED = "REJECTED";
    private static final PolicyFactory PLAIN_TEXT = new HtmlPolicyBuilder().toFactory();

    @Inject
    InspectionRepository inspectionRepository;

    @Inject
    InspectionPhotoRepository photoRepository;

    @Inject
    DamageFindingRepository findingRepository;

    @Inject
    InspectionAlertRepository alertRepository;

    @Inject
    OdometerReadingRepository odometerRepository;

    @Inject
    ChecklistResultRepository checklistResultRepository;

    @Inject
    ObdCodeRepository obdCodeRepository;

    @Inject
    ai.motoria.inspection.repository.ObdReportRepository obdReportRepository;

    @Inject
    InspectionEvaluator evaluator;

    @Inject
    InspectionAccess inspectionAccess;

    @Inject
    InspectionRequestService inspectionRequestService;

    @Inject
    InspectionMapper inspectionMapper;

    @Inject
    InspectionEventProducer eventProducer;

    @Inject
    InspectionVisionPort inspectionVisionPort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    MediaPort mediaPort;

    @Inject
    InspectionSettings settings;

    @Transactional
    public PageResponse<InspectionViews.Summary> tray(InspectionStatus status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        InspectionStatus effective = status == null ? InspectionStatus.IN_REVIEW : status;
        PanacheQuery<Inspection> query = inspectionRepository.findByStatus(effective, safePage, safeSize);
        return new PageResponse<>(query.list().stream().map(inspectionMapper::toSummary).toList(), safePage, safeSize,
                query.count());
    }

    @Transactional
    public InspectionViews.ReviewDetail detail(UUID inspectionId) {
        return detailOf(inspectionAccess.find(inspectionId));
    }

    @Audited
    @Transactional
    public InspectionViews.ReviewDetail correctReadings(UUID inspectionId, InspectionRequests.CorrectReadings request) {
        Inspection inspection = editable(inspectionId);
        Instant now = Instant.now();
        if (request.odometerKm() != null) {
            inspection.recordOdometer(request.odometerKm(), null, ReadingSource.ANALYST);
            Optional<OdometerReading> stored = odometerRepository.findByInspectionAndSource(inspection.getId(),
                    ReadingSource.ANALYST);
            if (stored.isPresent()) {
                stored.get().update(request.odometerKm(), now);
            } else {
                odometerRepository.persist(OdometerReading.record(inspection, request.odometerKm(), ReadingSource.ANALYST, now));
            }
        }
        if (request.vin() != null) {
            inspection.recordVin(ConsistencyPolicy.normalize(request.vin()), null, null);
        }
        if (request.plate() != null) {
            inspection.recordPlate(ConsistencyPolicy.normalize(request.plate()), null, null);
        }
        if (request.color() != null) {
            if (ConsistencyPolicy.familyOf(request.color()).isEmpty()) {
                throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_DECISION_INVALID, "Unknown color family");
            }
            inspection.recordColor(request.color(), null, null);
        }
        evaluator.evaluate(inspection);
        return detailOf(inspection);
    }

    @Audited
    @Transactional
    public InspectionViews.ReviewDetail addFinding(UUID inspectionId, InspectionRequests.AddFinding request) {
        Inspection inspection = editable(inspectionId);
        findingRepository.persist(DamageFinding.byAnalyst(inspection.getId(), request.panel(), request.damageType(),
                request.severity(), request.slot(), clean(request.notes()), settings.cost(request.severity())));
        findingRepository.flush();
        evaluator.evaluate(inspection);
        return detailOf(inspection);
    }

    @Audited
    @Transactional
    public InspectionViews.ReviewDetail reviewFinding(UUID inspectionId, UUID findingId,
                                                      InspectionRequests.ReviewFinding request) {
        Inspection inspection = editable(inspectionId);
        DamageFinding finding = findingRepository.findByIdOptional(findingId)
                .filter(candidate -> candidate.getInspectionId().equals(inspection.getId()))
                .orElseThrow(() -> new NotFoundException(InspectionErrorCodes.INSPECTION_FINDING_NOT_FOUND, "Finding not found"));
        try {
            finding.review(request.status());
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_DECISION_INVALID, exception.getMessage());
        }
        findingRepository.flush();
        evaluator.evaluate(inspection);
        return detailOf(inspection);
    }

    @Audited
    @Transactional
    public InspectionViews.ReviewDetail resolveAlert(UUID inspectionId, UUID alertId, InspectionRequests.ResolveAlert request) {
        Inspection inspection = editable(inspectionId);
        InspectionAlert alert = alertRepository.findByIdOptional(alertId)
                .filter(candidate -> candidate.getInspectionId().equals(inspection.getId()))
                .orElseThrow(() -> new NotFoundException(InspectionErrorCodes.INSPECTION_ALERT_NOT_FOUND, "Alert not found"));
        try {
            alert.resolve(request.status(), clean(request.note()), AuditSubject.current(), Instant.now());
        } catch (IllegalArgumentException exception) {
            String code = request.status() == AlertStatus.DISMISSED
                    ? InspectionErrorCodes.INSPECTION_ALERT_NOTE_REQUIRED
                    : InspectionErrorCodes.INSPECTION_DECISION_INVALID;
            throw new InvalidRequestException(code, exception.getMessage());
        }
        // A dismissed photo alert (false positive) gives the photo back to the inspection.
        if (request.status() == AlertStatus.DISMISSED && alert.getDetail() != null
                && (alert.getCode() == AlertCode.PHOTO_REUSED || alert.getCode() == AlertCode.PHOTO_OTHER_VEHICLE)) {
            photoRepository.findByInspectionAndSlot(inspection.getId(), alert.getDetail()).ifPresent(InspectionPhoto::accept);
        }
        alertRepository.flush();
        evaluator.evaluate(inspection);
        return detailOf(inspection);
    }

    @Audited
    @Transactional
    public InspectionViews.Inspection approve(UUID inspectionId, InspectionRequests.Approve request) {
        if (request.level() == InspectionLevel.NOT_CERTIFIED) {
            throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_DECISION_INVALID,
                    "Use reject to close an inspection without certification");
        }
        Inspection inspection = editable(inspectionId);
        evaluator.evaluate(inspection);
        boolean blockingOpen = alertRepository.listByInspection(inspection.getId()).stream()
                .anyMatch(alert -> alert.counts() && alert.getCode().blocking());
        if (blockingOpen) {
            throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_BLOCKING_ALERT_OPEN,
                    "A blocking alert (VIN or plate) is still open");
        }
        InspectionLevel proposed = inspection.getProposedLevel();
        try {
            inspection.approve(request.level(), AuditSubject.current(), clean(request.notes()), Instant.now());
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_LEVEL_ABOVE_MAXIMUM, exception.getMessage());
        }
        InspectionDecisions.confirmReadings(odometerRepository, inspection);
        inspectionVisionPort.recordHumanDecision(inspection.getAiInferenceId(), AuditSubject.current(),
                request.level() == proposed ? DECISION_APPROVED : DECISION_LEVEL_CHANGED);
        eventProducer.completed(inspection);
        return inspectionRequestService.view(inspection);
    }

    @Audited
    @Transactional
    public InspectionViews.Inspection reject(UUID inspectionId, InspectionRequests.Reject request) {
        Inspection inspection = editable(inspectionId);
        inspection.reject(clean(request.reason()), AuditSubject.current(), Instant.now());
        inspectionVisionPort.recordHumanDecision(inspection.getAiInferenceId(), AuditSubject.current(), DECISION_REJECTED);
        eventProducer.completed(inspection);
        return inspectionRequestService.view(inspection);
    }

    @Audited
    @Transactional
    public InspectionViews.Inspection reanalyze(UUID inspectionId) {
        Inspection inspection = editable(inspectionId);
        inspection.reanalyze(Instant.now());
        eventProducer.photosSubmitted(inspection);
        return inspectionRequestService.view(inspection);
    }

    /**
     * Locks an inspection in review and refuses self-review (the seller or the operator of the inspection).
     */
    private Inspection editable(UUID inspectionId) {
        Inspection inspection = inspectionAccess.findForUpdate(inspectionId);
        if (inspection.getStatus() != InspectionStatus.IN_REVIEW) {
            throw new InvalidStateException(InspectionErrorCodes.INSPECTION_INVALID_STATE, "The inspection is not in review");
        }
        if (inspection.involves(inspectionAccess.currentUserId())) {
            throw new ForbiddenOperationException(InspectionErrorCodes.INSPECTION_SELF_REVIEW_FORBIDDEN,
                    "An analyst cannot review an inspection of their own");
        }
        return inspection;
    }

    private InspectionViews.ReviewDetail detailOf(Inspection inspection) {
        Optional<VehicleSnapshot> vehicle = vehicleRegistryPort.findVehicle(inspection.getVehicleId());
        InspectionViews.Readings readings = new InspectionViews.Readings(
                inspection.getOdometerKm(),
                inspection.getOdometerConfidence(),
                inspection.getOdometerSource(),
                inspection.getDeclaredMileage(),
                odometerRepository.maxConfirmed(inspection.getCountryCode(), inspection.getPlate(), inspection.getId())
                        .orElse(null),
                odometerRepository.maxDeclared(inspection.getCountryCode(), inspection.getPlate(), inspection.getId())
                        .orElse(null),
                inspection.getVinObserved(),
                inspection.getVinConfidence(),
                inspection.getVinMatch(),
                vehicle.flatMap(snapshot -> snapshot.attribute("VIN")).orElse(null),
                inspection.getPlateObserved(),
                inspection.getPlateConfidence(),
                inspection.getPlateMatch(),
                inspection.getPlate(),
                inspection.getColorObserved(),
                inspection.getColorConfidence(),
                inspection.getColorMatch(),
                vehicle.flatMap(snapshot -> snapshot.attribute("COLOR")).orElse(null));
        return new InspectionViews.ReviewDetail(
                inspectionRequestService.view(inspection),
                vehicle.flatMap(snapshot -> snapshot.attribute("BRAND")).orElse(null),
                vehicle.flatMap(snapshot -> snapshot.attribute("MODEL")).orElse(null),
                vehicle.flatMap(snapshot -> snapshot.attribute("YEAR")).orElse(null),
                photoRepository.listByInspection(inspection.getId()).stream()
                        .map(photo -> inspectionMapper.toReview(photo,
                                mediaPort.findMedia(photo.getMediaId()).map(MediaSnapshot::publicUrl).orElse(null)))
                        .toList(),
                findingRepository.listByInspection(inspection.getId()).stream().map(inspectionMapper::toView).toList(),
                alertRepository.listByInspection(inspection.getId()).stream().map(inspectionMapper::toView).toList(),
                readings,
                checklistResultRepository.listByInspection(inspection.getId()).stream().map(inspectionMapper::toView).toList(),
                obdCodeRepository.listByInspection(inspection.getId()).stream().map(inspectionMapper::toView).toList(),
                obdReportRepository.findLatest(inspection.getId()).map(InspectionCaptureService::summary).orElse(null),
                new InspectionViews.AiView(inspection.getAiInferenceId(), inspection.getAiProvider(), inspection.getAiModel(),
                        inspection.getAiPromptVersion(), inspection.getAiConfidence(), inspection.getAnalyzedAt()),
                inspection.getProposedLevel(),
                inspection.getMaxLevel(),
                inspection.getReviewReasons() == null ? java.util.List.of() : java.util.List.copyOf(inspection.getReviewReasons()),
                inspection.getReviewer(),
                inspection.getDecisionNotes(),
                inspection.getSellerId(),
                inspection.getCheckedInBy());
    }

    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String text = PLAIN_TEXT.sanitize(value).trim();
        return text.isEmpty() ? null : text;
    }
}
