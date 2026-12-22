package ai.motoria.inspection.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.OperatorContext;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.PhotoSlotSnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.inspection.domain.CaptureLocationPolicy;
import ai.motoria.inspection.domain.ChecklistItem;
import ai.motoria.inspection.domain.ChecklistResult;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionPhoto;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.common.port.DtcCatalogHit;
import ai.motoria.inspection.domain.DtcCode;
import ai.motoria.inspection.domain.DtcResolution;
import ai.motoria.inspection.domain.ObdCode;
import ai.motoria.inspection.domain.ObdCodeOrigin;
import ai.motoria.inspection.domain.ObdCodeStatus;
import ai.motoria.inspection.domain.ObdReport;
import ai.motoria.inspection.dto.InspectionRequests;
import ai.motoria.inspection.dto.InspectionViews;
import ai.motoria.inspection.event.InspectionEventProducer;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import ai.motoria.inspection.mapper.InspectionMapper;
import ai.motoria.inspection.repository.ChecklistItemRepository;
import ai.motoria.inspection.repository.ChecklistResultRepository;
import ai.motoria.inspection.repository.InspectionPhotoRepository;
import ai.motoria.inspection.repository.ObdCodeRepository;
import ai.motoria.inspection.repository.ObdReportRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Certified capture at the partner (base requirement "Captura certificada en el aliado", F2 design D1 step 2): check-in,
 * photos signed with the operator and the device location, mechanical checklist with OBD codes, and the end of the
 * capture. Every appointment transition goes through the partner port in the same transaction.
 */
@ApplicationScoped
public class InspectionCaptureService {

    static final String INSPECTION_PHOTO_KIND = "INSPECTION_PHOTO";
    private static final PolicyFactory PLAIN_TEXT = new HtmlPolicyBuilder().toFactory();

    @Inject
    InspectionAccess inspectionAccess;

    @Inject
    InspectionPhotoRepository photoRepository;

    @Inject
    ChecklistItemRepository checklistItemRepository;

    @Inject
    ChecklistResultRepository checklistResultRepository;

    @Inject
    ObdCodeRepository obdCodeRepository;

    @Inject
    PartnerSchedulingPort partnerSchedulingPort;

    @Inject
    MediaPort mediaPort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    InspectionEventProducer eventProducer;

    @Inject
    InspectionMapper inspectionMapper;

    @Inject
    InspectionRequestService inspectionRequestService;

    @Inject
    ObdReportRepository obdReportRepository;

    @Inject
    DtcResolver dtcResolver;

    @Inject
    ObdReportService obdReportService;

    @Audited
    @Transactional
    public InspectionViews.Inspection checkIn(UUID inspectionId) {
        Inspection inspection = inspectionAccess.findForUpdate(inspectionId);
        inspectionAccess.assertOperator(inspection);
        UUID operatorId = inspectionAccess.currentUserId();
        if (inspection.getStatus() != InspectionStatus.SCHEDULED) {
            throw new InvalidStateException(InspectionErrorCodes.INSPECTION_INVALID_STATE, "The inspection is not scheduled");
        }
        partnerSchedulingPort.checkIn(inspection.getAppointmentId(), operatorId);
        inspection.startCapture(operatorId, Instant.now());
        return inspectionRequestService.view(inspection);
    }

    @Audited
    @Transactional
    public InspectionViews.Inspection noShow(UUID inspectionId) {
        Inspection inspection = inspectionAccess.findForUpdate(inspectionId);
        inspectionAccess.assertOperator(inspection);
        if (inspection.getStatus() != InspectionStatus.SCHEDULED) {
            throw new InvalidStateException(InspectionErrorCodes.INSPECTION_INVALID_STATE, "The inspection is not scheduled");
        }
        partnerSchedulingPort.markNoShow(inspection.getAppointmentId(), inspectionAccess.currentUserId());
        inspection.unschedule();
        return inspectionRequestService.view(inspection);
    }

    @Transactional
    public InspectionViews.CaptureSession session(UUID inspectionId) {
        Inspection inspection = inspectionAccess.find(inspectionId);
        OperatorContext context = inspectionAccess.assertOperator(inspection);
        Optional<VehicleSnapshot> vehicle = vehicleRegistryPort.findVehicle(inspection.getVehicleId());
        List<InspectionViews.SlotView> slots = mediaPort.photoProtocol(inspection.getCountryCode()).stream()
                .map(slot -> new InspectionViews.SlotView(slot.code(), slot.required(), slot.order(), slot.instructionKey()))
                .toList();
        return new InspectionViews.CaptureSession(
                inspection.getId(),
                inspection.getStatus(),
                inspection.getCountryCode(),
                inspection.getPlate(),
                vehicle.flatMap(snapshot -> snapshot.attribute("BRAND")).orElse(null),
                vehicle.flatMap(snapshot -> snapshot.attribute("MODEL")).orElse(null),
                vehicle.flatMap(snapshot -> snapshot.attribute("YEAR")).orElse(null),
                context.partnerName(),
                context.mechanicalCheckOffered(),
                slots,
                photoRepository.listByInspection(inspection.getId()).stream().map(inspectionMapper::toCaptured).toList(),
                checklistItemRepository.listActive(inspection.getCountryCode()).stream().map(inspectionMapper::toView).toList(),
                checklistResultRepository.listByInspection(inspection.getId()).stream().map(inspectionMapper::toView).toList(),
                obdCodeRepository.listByInspection(inspection.getId()).stream().map(inspectionMapper::toView).toList(),
                obdReportRepository.findLatest(inspection.getId()).map(InspectionCaptureService::summary).orElse(null));
    }

    static InspectionViews.ObdReportSummary summary(ObdReport report) {
        return new InspectionViews.ObdReportSummary(report.getId(), report.getFileName(), report.getContentType(),
                report.getSizeBytes(), report.getProtocol(), report.getDetectedVin(), report.getDetectedKm(),
                report.getCodeCount(), report.isNoCodes(), report.isAiUsed(), report.getCreatedAt());
    }

    @Audited
    @Transactional
    public InspectionViews.CaptureSession capturePhoto(UUID inspectionId, String slot,
                                                       InspectionRequests.CapturePhoto request) {
        Inspection inspection = inspectionAccess.findForUpdate(inspectionId);
        OperatorContext context = inspectionAccess.assertOperator(inspection);
        UUID operatorId = inspectionAccess.currentUserId();
        assertCapturing(inspection);
        String code = slot == null ? "" : slot.trim().toUpperCase(Locale.ROOT);
        boolean known = mediaPort.photoProtocol(inspection.getCountryCode()).stream()
                .anyMatch(protocolSlot -> protocolSlot.code().equals(code));
        if (!known) {
            throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_PHOTO_SLOT_UNKNOWN, "Unknown photo slot");
        }
        MediaSnapshot media = mediaPort.findMedia(request.mediaId())
                .filter(MediaSnapshot::isConfirmed)
                .filter(candidate -> INSPECTION_PHOTO_KIND.equals(candidate.kind()))
                .filter(candidate -> operatorId.equals(candidate.ownerId()))
                .filter(candidate -> code.equals(candidate.photoSlot()))
                .orElseThrow(() -> new BusinessRuleException(InspectionErrorCodes.INSPECTION_PHOTO_INVALID,
                        "The photo must be a confirmed inspection photo of this slot uploaded by the operator"));

        CaptureLocationPolicy.Result location = CaptureLocationPolicy.evaluate(request.latitude(), request.longitude(),
                request.accuracyMeters(), context.latitude(), context.longitude(), context.geofenceRadiusMeters());
        Optional<InspectionPhoto> existing = photoRepository.findByInspectionAndSlot(inspection.getId(), code);
        if (existing.isPresent()) {
            existing.get().replaceCapture(media.id(), operatorId, request.latitude(), request.longitude(),
                    request.accuracyMeters(), request.capturedAt(), location);
        } else {
            photoRepository.persist(InspectionPhoto.captured(inspection.getId(), inspection.getVehicleId(), code, media.id(),
                    operatorId, request.latitude(), request.longitude(), request.accuracyMeters(), request.capturedAt(),
                    location));
        }
        try {
            photoRepository.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(InspectionErrorCodes.INSPECTION_PHOTO_CONFLICT,
                        "Another photo was saved for this slot at the same time; reload and try again");
            }
            throw exception;
        }
        return session(inspectionId);
    }

    @Audited
    @Transactional
    public InspectionViews.CaptureSession saveChecklist(UUID inspectionId, InspectionRequests.SaveChecklist request) {
        Inspection inspection = inspectionAccess.findForUpdate(inspectionId);
        OperatorContext context = inspectionAccess.assertOperator(inspection);
        assertCapturing(inspection);
        if (!context.mechanicalCheckOffered()) {
            throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_CHECKLIST_NOT_OFFERED,
                    "The partner does not offer the mechanical check");
        }
        Map<String, ChecklistItem> items = checklistItemRepository.listActive(inspection.getCountryCode()).stream()
                .collect(Collectors.toMap(ChecklistItem::getCode, Function.identity()));
        Set<String> codes = request.items().stream().map(InspectionRequests.ChecklistLine::code).collect(Collectors.toSet());
        if (codes.size() != request.items().size()) {
            throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_CHECKLIST_INVALID, "Repeated checklist item");
        }
        List<String> unknown = codes.stream().filter(code -> !items.containsKey(code)).sorted().toList();
        if (!unknown.isEmpty()) {
            throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_CHECKLIST_ITEM_UNKNOWN, "Unknown checklist item",
                    unknown);
        }
        Map<String, ChecklistResult> stored = checklistResultRepository.listByInspection(inspection.getId()).stream()
                .collect(Collectors.toMap(ChecklistResult::getItemCode, Function.identity()));
        for (InspectionRequests.ChecklistLine line : request.items()) {
            String notes = clean(line.notes());
            ChecklistResult result = stored.get(line.code());
            if (result == null) {
                checklistResultRepository.persist(ChecklistResult.record(inspection.getId(), line.code(), line.result(), notes));
            } else {
                result.update(line.result(), notes);
            }
        }
        saveObdLines(inspection, request.obdCodes());
        return session(inspectionId);
    }

    /**
     * Every required slot must be captured; the appointment is completed and the analysis starts.
     */
    @Audited
    @Transactional
    public InspectionViews.Inspection completeCapture(UUID inspectionId) {
        Inspection inspection = inspectionAccess.findForUpdate(inspectionId);
        inspectionAccess.assertOperator(inspection);
        assertCapturing(inspection);
        Set<String> captured = photoRepository.listByInspection(inspection.getId()).stream()
                .map(InspectionPhoto::getSlot)
                .collect(Collectors.toSet());
        List<String> missing = mediaPort.photoProtocol(inspection.getCountryCode()).stream()
                .filter(PhotoSlotSnapshot::required)
                .map(PhotoSlotSnapshot::code)
                .filter(code -> !captured.contains(code))
                .toList();
        if (!missing.isEmpty()) {
            throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_CAPTURE_INCOMPLETE,
                    "Required protocol photos are missing", missing);
        }
        partnerSchedulingPort.complete(inspection.getAppointmentId(), inspectionAccess.currentUserId());
        inspection.submitCapture(Instant.now());
        eventProducer.photosSubmitted(inspection);
        return inspectionRequestService.view(inspection);
    }

    private void assertCapturing(Inspection inspection) {
        if (inspection.getStatus() != InspectionStatus.CAPTURING) {
            throw new InvalidStateException(InspectionErrorCodes.INSPECTION_INVALID_STATE,
                    "The capture has not started or is already closed");
        }
    }

    /**
     * add-lectura-obd: the list of the screen replaces the stored one. Each code is resolved against the catalog of the
     * vehicle's make; a code kept from an imported report keeps its origin, report and failure byte.
     */
    private void saveObdLines(Inspection inspection, List<InspectionRequests.ObdLine> obdLines) {
        Map<String, ObdCode> previous = obdCodeRepository.listByInspection(inspection.getId()).stream()
                .collect(Collectors.toMap(ObdCode::getCode, Function.identity(), (first, second) -> first));
        Map<String, InspectionRequests.ObdLine> lines = new java.util.LinkedHashMap<>();
        for (InspectionRequests.ObdLine line : obdLines) {
            String code = DtcCode.normalize(DtcCode.protocolOf(line.code().trim()), line.code()).orElseThrow(() ->
                    new InvalidRequestException(InspectionErrorCodes.INSPECTION_CHECKLIST_INVALID, "Invalid OBD code"));
            lines.putIfAbsent(code, line);
        }
        obdCodeRepository.deleteByInspection(inspection.getId());
        if (lines.isEmpty()) {
            return;
        }
        ObdVehicle vehicle = obdReportService.vehicle(inspection);
        Map<String, DtcCatalogHit> hits = dtcResolver.lookup(lines.keySet(), vehicle);
        for (Map.Entry<String, InspectionRequests.ObdLine> entry : lines.entrySet()) {
            InspectionRequests.ObdLine line = entry.getValue();
            ObdCode before = previous.get(entry.getKey());
            ObdCodeStatus status = line.status() != null ? line.status()
                    : before != null ? before.getStatus() : ObdCodeStatus.ACTIVE;
            String faultByte = line.faultByte() != null ? line.faultByte().toUpperCase(Locale.ROOT)
                    : before != null ? before.getFaultByte() : null;
            DtcResolution resolution = dtcResolver.resolve(entry.getKey(), status, hits.get(entry.getKey()));
            obdCodeRepository.persist(ObdCode.record(inspection.getId(), resolution.protocol(), entry.getKey(),
                    clean(line.description()), status, faultByte,
                    before != null ? before.getOrigin() : ObdCodeOrigin.MANUAL,
                    before != null ? before.getReportId() : null, resolution));
        }
    }

    static String clean(String value) {
        if (value == null) {
            return null;
        }
        String text = PLAIN_TEXT.sanitize(value).trim();
        return text.isEmpty() ? null : text;
    }
}
