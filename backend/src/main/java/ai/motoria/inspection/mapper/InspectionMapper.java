package ai.motoria.inspection.mapper;

import ai.motoria.common.port.PartnerAppointmentSnapshot;
import ai.motoria.common.port.CertificationSnapshot;
import ai.motoria.inspection.domain.ChecklistItem;
import ai.motoria.inspection.domain.ChecklistResult;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionAlert;
import ai.motoria.inspection.domain.InspectionPhoto;
import ai.motoria.inspection.domain.DtcCode;
import ai.motoria.inspection.domain.DtcSeverity;
import ai.motoria.inspection.domain.ObdCode;
import ai.motoria.inspection.domain.ObdCriticality;
import ai.motoria.inspection.service.ObdSettings;
import ai.motoria.inspection.dto.InspectionViews;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;

/**
 * Plain mapper of the inspection module.
 */
@ApplicationScoped
public class InspectionMapper {

    @Inject
    ObdSettings obdSettings;

    public InspectionViews.Inspection toView(Inspection inspection, PartnerAppointmentSnapshot appointment,
                                             CertificationSnapshot certification) {
        return new InspectionViews.Inspection(
                inspection.getId(),
                inspection.getListingId(),
                inspection.getVehicleId(),
                inspection.getPlate(),
                inspection.getMode(),
                inspection.getStatus(),
                inspection.getDeclaredMileage(),
                inspection.getAcceptedFee() == null ? null
                        : new InspectionViews.Fee(inspection.getAcceptedFee(), inspection.getCurrency()),
                appointment == null ? null : toView(appointment),
                inspection.isPartnerSeal(),
                inspection.getFinalLevel(),
                inspection.getRejectionReason(),
                certification == null ? null : toView(certification),
                inspection.getCreatedAt(),
                inspection.getSubmittedAt(),
                inspection.getAnalyzedAt(),
                inspection.getDecidedAt(),
                inspection.getChargeId(),
                null);
    }

    public InspectionViews.AppointmentView toView(PartnerAppointmentSnapshot appointment) {
        return new InspectionViews.AppointmentView(
                appointment.id(),
                appointment.partnerId(),
                appointment.partnerName(),
                appointment.startsAt(),
                appointment.endsAt(),
                appointment.status());
    }

    public InspectionViews.CertificationView toView(CertificationSnapshot certification) {
        return new InspectionViews.CertificationView(
                certification.id(),
                certification.level(),
                certification.status(),
                certification.issuedAt(),
                certification.validUntil(),
                certification.isActiveAt(Instant.now()));
    }

    public InspectionViews.Summary toSummary(Inspection inspection) {
        return new InspectionViews.Summary(
                inspection.getId(),
                inspection.getListingId(),
                inspection.getPlate(),
                inspection.getMode(),
                inspection.getStatus(),
                inspection.getProposedLevel(),
                inspection.getFinalLevel(),
                inspection.getReviewReasons() == null ? java.util.List.of() : java.util.List.copyOf(inspection.getReviewReasons()),
                inspection.getAiConfidence(),
                inspection.getRejectionReason(),
                inspection.getCreatedAt(),
                inspection.getUpdatedAt());
    }

    public InspectionViews.CapturedPhoto toCaptured(InspectionPhoto photo) {
        return new InspectionViews.CapturedPhoto(
                photo.getSlot(),
                photo.getMediaId(),
                photo.getCapturedAt(),
                photo.getDistanceMeters(),
                photo.isOutsideGeofence(),
                !photo.hasLocation());
    }

    public InspectionViews.ReviewPhoto toReview(InspectionPhoto photo, String publicUrl) {
        return new InspectionViews.ReviewPhoto(
                photo.getSlot(),
                photo.getMediaId(),
                publicUrl,
                photo.getSource(),
                photo.getStatus(),
                photo.getRejectionReason(),
                photo.getSimilarMediaId(),
                photo.getSimilarityDistance(),
                photo.getDistanceMeters(),
                photo.isOutsideGeofence(),
                photo.getCapturedBy(),
                photo.getCapturedAt());
    }

    public InspectionViews.Finding toView(DamageFinding finding) {
        return new InspectionViews.Finding(
                finding.getId(),
                finding.getPanel(),
                finding.getDamageType(),
                finding.getSeverity(),
                finding.getPhotoSlot(),
                finding.getBoxX(),
                finding.getBoxY(),
                finding.getBoxWidth(),
                finding.getBoxHeight(),
                finding.getConfidence(),
                finding.getCostMin(),
                finding.getCostMax(),
                finding.getCurrency(),
                finding.getSource(),
                finding.getStatus(),
                finding.getNotes());
    }

    public InspectionViews.Alert toView(InspectionAlert alert) {
        return new InspectionViews.Alert(
                alert.getId(),
                alert.getCode(),
                alert.getSeverity(),
                alert.isFraudSignal(),
                alert.getCode().blocking(),
                alert.getDetail(),
                alert.getStatus(),
                alert.getResolvedBy(),
                alert.getResolvedAt(),
                alert.getResolutionNote());
    }

    public InspectionViews.ChecklistItem toView(ChecklistItem item) {
        return new InspectionViews.ChecklistItem(
                item.getCode(),
                item.getCategory(),
                item.isRequired(),
                item.getDisplayOrder(),
                item.getLabelKey(),
                item.getFailEffect(),
                item.isActive());
    }

    public InspectionViews.ChecklistResult toView(ChecklistResult result) {
        return new InspectionViews.ChecklistResult(result.getItemCode(), result.getResult(), result.getNotes());
    }

    public InspectionViews.Obd toView(ObdCode code) {
        return new InspectionViews.Obd(code.getCode(), code.getProtocol(), code.getCatalogDescription(),
                code.getDescription(), code.getStatus(), code.getFaultByte(), code.getSeverity(), code.getSystem(),
                code.getCatalogSource(), code.getCatalogDescription() != null, DtcCode.isManufacturerSpecific(code.getCode()),
                code.getOrigin(), ObdCriticality.critical(code.getStatus(), code.getSeverity(),
                        obdSettings == null ? DtcSeverity.CRITICAL : obdSettings.sealCriticalMinSeverity()));
    }
}
