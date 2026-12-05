package ai.motoria.inspection.service;

import ai.motoria.common.port.InspectionVisionResult;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.SimilarPhoto;
import ai.motoria.common.port.VisionDamage;
import ai.motoria.common.port.VisionPhoto;
import ai.motoria.common.port.VisionReading;
import ai.motoria.inspection.domain.AlertCode;
import ai.motoria.inspection.domain.AlertDraft;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.DamageSeverity;
import ai.motoria.inspection.domain.DamageType;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.domain.InspectionPhoto;
import ai.motoria.inspection.domain.OdometerPolicy;
import ai.motoria.inspection.domain.OdometerReading;
import ai.motoria.inspection.domain.PhotoReusePolicy;
import ai.motoria.inspection.domain.PhotoSource;
import ai.motoria.inspection.domain.ReadingSource;
import ai.motoria.inspection.domain.VehiclePanel;
import ai.motoria.inspection.event.InspectionEventProducer;
import ai.motoria.inspection.repository.DamageFindingRepository;
import ai.motoria.inspection.repository.InspectionPhotoRepository;
import ai.motoria.inspection.repository.InspectionRepository;
import ai.motoria.inspection.repository.OdometerReadingRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Transactional steps of the analysis (F2 design D10): each one re-reads and locks the inspection and acts only while
 * it is still waiting for the analysis, so a redelivered event is harmless.
 */
@ApplicationScoped
public class InspectionAnalysisTx {

    static final String REJECTION_REUSED = "PHOTO_REUSED";
    static final String REJECTION_OTHER_VEHICLE = "PHOTO_OTHER_VEHICLE";

    @Inject
    InspectionRepository inspectionRepository;

    @Inject
    InspectionPhotoRepository photoRepository;

    @Inject
    DamageFindingRepository findingRepository;

    @Inject
    OdometerReadingRepository odometerRepository;

    @Inject
    InspectionEvaluator evaluator;

    @Inject
    InspectionEventProducer eventProducer;

    @Inject
    PartnerSchedulingPort partnerSchedulingPort;

    @Inject
    MediaPort mediaPort;

    @Inject
    InspectionSettings settings;

    /**
     * Snapshot of what the analysis needs, or empty when the inspection is not waiting for it.
     */
    public record AnalysisInput(
            UUID inspectionId,
            UUID sellerId,
            UUID vehicleId,
            InspectionMode mode,
            List<VisionPhoto> photos) {
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Optional<AnalysisInput> prepare(UUID inspectionId) {
        Optional<Inspection> found = inspectionRepository.findByIdOptional(inspectionId)
                .filter(Inspection::isWaitingForAnalysis);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Inspection inspection = found.get();
        List<VisionPhoto> photos = photoRepository.listByInspection(inspectionId).stream()
                .map(photo -> new VisionPhoto(photo.getSlot(), photo.getMediaId()))
                .toList();
        return Optional.of(new AnalysisInput(inspection.getId(), inspection.getSellerId(), inspection.getVehicleId(),
                inspection.getMode(), photos));
    }

    /**
     * Integrity step (F2 design D5): rejects reused photos and raises their alerts. Returns the photos that stay
     * accepted for the model.
     *
     * @param similarByMedia similar photos of each media, computed by the media module outside this transaction
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public List<VisionPhoto> applyIntegrity(UUID inspectionId, Map<UUID, List<SimilarPhoto>> similarByMedia) {
        Optional<Inspection> found = inspectionRepository.findForUpdate(inspectionId).filter(Inspection::isWaitingForAnalysis);
        if (found.isEmpty()) {
            return List.of();
        }
        Inspection inspection = found.get();
        List<AlertDraft> drafts = new ArrayList<>();
        List<VisionPhoto> accepted = new ArrayList<>();
        for (InspectionPhoto photo : photoRepository.listByInspection(inspectionId)) {
            Optional<SimilarPhoto> reused = PhotoReusePolicy.offending(
                    similarByMedia.getOrDefault(photo.getMediaId(), List.of()),
                    inspection.getSellerId(), inspection.getVehicleId(), photoRepository::vehicleOfMedia);
            if (reused.isPresent()) {
                photo.reject(REJECTION_REUSED, reused.get().mediaId(), reused.get().distance());
                drafts.add(AlertDraft.of(AlertCode.PHOTO_REUSED, photo.getSlot()));
                continue;
            }
            if (photo.getSource() == PhotoSource.SELLER_UPLOAD) {
                Boolean exif = mediaPort.findMedia(photo.getMediaId()).map(MediaSnapshot::exifPresent).orElse(null);
                if (Boolean.FALSE.equals(exif)) {
                    drafts.add(AlertDraft.of(AlertCode.PHOTO_METADATA_MISSING, photo.getSlot()));
                }
            }
            if (photo.isAccepted()) {
                accepted.add(new VisionPhoto(photo.getSlot(), photo.getMediaId()));
            }
        }
        evaluator.raise(inspection, drafts);
        return accepted;
    }

    /**
     * Stores the model result, re-runs the rules and routes the case: analyst or automatic close.
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void applyVision(UUID inspectionId, InspectionVisionResult result) {
        Optional<Inspection> found = inspectionRepository.findForUpdate(inspectionId).filter(Inspection::isWaitingForAnalysis);
        if (found.isEmpty()) {
            Log.infov("Analysis result ignored for inspection {0}: not waiting for it", inspectionId);
            return;
        }
        Inspection inspection = found.get();
        Instant now = Instant.now();
        inspection.recordAiAnalysis(result.inferenceId(), result.provider(), result.model(), result.promptVersion(),
                result.overallConfidence(), now);

        evaluator.clearOpen(inspection, EnumSet.of(AlertCode.AI_ANALYSIS_FAILED, AlertCode.LOW_CONFIDENCE));
        List<AlertDraft> drafts = new ArrayList<>();
        if (!result.succeeded()) {
            drafts.add(AlertDraft.of(AlertCode.AI_ANALYSIS_FAILED, result.failureCode()));
        } else if (result.overallConfidence() < settings.minConfidence()) {
            drafts.add(AlertDraft.of(AlertCode.LOW_CONFIDENCE));
        }

        findingRepository.deleteAiFindings(inspectionId);
        for (VisionDamage damage : result.damages()) {
            Optional<VehiclePanel> panel = parse(VehiclePanel.class, damage.panel());
            Optional<DamageType> type = parse(DamageType.class, damage.damageType());
            Optional<DamageSeverity> severity = parse(DamageSeverity.class, damage.severity());
            if (panel.isEmpty() || type.isEmpty() || severity.isEmpty()) {
                continue;
            }
            findingRepository.persist(DamageFinding.fromAi(inspectionId, panel.get(), type.get(), severity.get(),
                    damage.slot(), damage.x(), damage.y(), damage.width(), damage.height(), damage.confidence(),
                    settings.cost(severity.get())));
        }

        for (InspectionPhoto photo : photoRepository.listByInspection(inspectionId)) {
            if (result.otherVehicleSlots().contains(photo.getSlot()) && photo.isAccepted()) {
                photo.reject(REJECTION_OTHER_VEHICLE, null, null);
                drafts.add(AlertDraft.of(AlertCode.PHOTO_OTHER_VEHICLE, photo.getSlot()));
            }
            if (result.editSuspectedSlots().contains(photo.getSlot())) {
                drafts.add(AlertDraft.of(AlertCode.PHOTO_EDIT_SUSPECTED, photo.getSlot()));
            }
        }

        applyReadings(inspection, result, now);
        evaluator.raise(inspection, drafts);
        boolean review = evaluator.evaluate(inspection);
        eventProducer.aiCompleted(inspection, review);
        if (review) {
            inspection.sendToReview();
            eventProducer.reviewRequired(inspection);
        } else {
            inspection.completeAutomatically(now);
            InspectionDecisions.confirmReadings(odometerRepository, inspection);
            eventProducer.completed(inspection);
        }
        recordPartnerOutcome(inspection);
    }

    private void applyReadings(Inspection inspection, InspectionVisionResult result, Instant now) {
        VisionReading odometer = result.odometer();
        if (inspection.getOdometerSource() == ReadingSource.ANALYST) {
            Log.debugv("Odometer typed by the analyst kept for inspection {0}", inspection.getId());
        } else if (odometer != null) {
            Integer km = OdometerPolicy.toKilometers(odometer.value(), odometer.unit());
            inspection.recordOdometer(km, odometer.confidence(), ReadingSource.AI_PHOTO);
            if (km != null) {
                Optional<OdometerReading> stored = odometerRepository.findByInspectionAndSource(inspection.getId(),
                        ReadingSource.AI_PHOTO);
                if (stored.isPresent()) {
                    stored.get().update(km, now);
                } else {
                    odometerRepository.persist(OdometerReading.record(inspection, km, ReadingSource.AI_PHOTO, now));
                }
            }
        } else {
            inspection.recordOdometer(null, null, null);
        }
        if (result.vin() != null) {
            inspection.recordVin(result.vin().value(), result.vin().confidence(), null);
        }
        if (result.plate() != null) {
            inspection.recordPlate(result.plate().value(), result.plate().confidence(), null);
        }
        if (result.color() != null) {
            inspection.recordColor(result.color().value(), result.color().confidence(), null);
        }
    }

    private static <E extends Enum<E>> Optional<E> parse(Class<E> type, String value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(Enum.valueOf(type, value));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    /**
     * Quality data of the partner session: total and rejected photos, and whether the capture lost the seal.
     */
    private void recordPartnerOutcome(Inspection inspection) {
        if (inspection.getMode() != InspectionMode.PARTNER || inspection.getAppointmentId() == null) {
            return;
        }
        List<InspectionPhoto> photos = photoRepository.listByInspection(inspection.getId());
        int rejected = (int) photos.stream().filter(photo -> !photo.isAccepted()).count();
        partnerSchedulingPort.recordCaptureOutcome(inspection.getAppointmentId(), photos.size(), rejected,
                !inspection.isPartnerSeal());
    }
}
