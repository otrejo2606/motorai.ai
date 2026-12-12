package ai.motoria.inspection.dto;

import ai.motoria.inspection.domain.AlertCode;
import ai.motoria.inspection.domain.AlertSeverity;
import ai.motoria.inspection.domain.AlertStatus;
import ai.motoria.inspection.domain.ChecklistCategory;
import ai.motoria.inspection.domain.ChecklistOutcome;
import ai.motoria.inspection.domain.DamageSeverity;
import ai.motoria.inspection.domain.DamageType;
import ai.motoria.inspection.domain.FailEffect;
import ai.motoria.inspection.domain.FindingSource;
import ai.motoria.inspection.domain.FindingStatus;
import ai.motoria.inspection.domain.InspectionLevel;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.inspection.domain.MatchResult;
import ai.motoria.inspection.domain.PhotoSource;
import ai.motoria.inspection.domain.PhotoStatus;
import ai.motoria.inspection.domain.ReadingSource;
import ai.motoria.inspection.domain.VehiclePanel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Response bodies of the inspection API (F2 design D9). Seller and operator views never carry alerts, so the fraud
 * rules are not exposed to the people they check.
 */
public final class InspectionViews {

    private InspectionViews() {
    }

    public record Fee(
            BigDecimal amount,
            String currency) {
    }

    /**
     * @param blockers    codes that prevent the request (for example INSPECTION_VEHICLE_NOT_VERIFIED)
     * @param missingSlots required protocol slots without photo (REMOTE mode)
     * @param remoteFee   null when no fee is configured (no charge during the pilot)
     */
    public record Options(
            UUID listingId,
            boolean eligible,
            List<String> blockers,
            List<String> missingSlots,
            UUID activeInspectionId,
            Fee remoteFee,
            Fee partnerFee,
            long validityDays) {
    }

    public record AppointmentView(
            UUID id,
            UUID partnerId,
            String partnerName,
            Instant startsAt,
            Instant endsAt,
            String status) {
    }

    public record CertificationView(
            UUID id,
            String level,
            String status,
            Instant issuedAt,
            Instant validUntil,
            boolean valid) {
    }

    /**
     * Seller and operator view of an inspection.
     */
    public record Inspection(
            UUID id,
            UUID listingId,
            UUID vehicleId,
            String plate,
            InspectionMode mode,
            InspectionStatus status,
            Integer declaredMileage,
            Fee acceptedFee,
            AppointmentView appointment,
            boolean partnerSeal,
            InspectionLevel finalLevel,
            String rejectionReason,
            CertificationView certification,
            Instant createdAt,
            Instant submittedAt,
            Instant analyzedAt,
            Instant decidedAt,
            UUID chargeId,
            String checkoutUrl) {

        /** add-cobros-motoria: the answer that creates the inspection carries where to pay. */
        public Inspection withCheckout(String url) {
            return new Inspection(id, listingId, vehicleId, plate, mode, status, declaredMileage, acceptedFee, appointment,
                    partnerSeal, finalLevel, rejectionReason, certification, createdAt, submittedAt, analyzedAt, decidedAt,
                    chargeId, url);
        }
    }

    public record Summary(
            UUID id,
            UUID listingId,
            String plate,
            InspectionMode mode,
            InspectionStatus status,
            InspectionLevel proposedLevel,
            InspectionLevel finalLevel,
            List<String> reviewReasons,
            BigDecimal aiConfidence,
            String rejectionReason,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record SlotView(
            String code,
            boolean required,
            int order,
            String instructionKey) {
    }

    public record CapturedPhoto(
            String slot,
            UUID mediaId,
            Instant capturedAt,
            Integer distanceMeters,
            boolean outsideGeofence,
            boolean locationMissing) {
    }

    public record ChecklistItem(
            String code,
            ChecklistCategory category,
            boolean required,
            int order,
            String labelKey,
            FailEffect failEffect,
            boolean active) {
    }

    public record ChecklistResult(
            String code,
            ChecklistOutcome result,
            String notes) {
    }

    public record Obd(
            String code,
            String description) {
    }

    /**
     * What the partner operator needs to capture: protocol, captured photos, checklist and OBD codes.
     */
    public record CaptureSession(
            UUID inspectionId,
            InspectionStatus status,
            String countryCode,
            String plate,
            String brand,
            String model,
            String year,
            String partnerName,
            boolean mechanicalCheckOffered,
            List<SlotView> slots,
            List<CapturedPhoto> photos,
            List<ChecklistItem> checklistItems,
            List<ChecklistResult> checklistResults,
            List<Obd> obdCodes) {
    }

    public record ReviewPhoto(
            String slot,
            UUID mediaId,
            String publicUrl,
            PhotoSource source,
            PhotoStatus status,
            String rejectionReason,
            UUID similarMediaId,
            Integer similarityDistance,
            Integer distanceMeters,
            boolean outsideGeofence,
            UUID capturedBy,
            Instant capturedAt) {
    }

    public record Finding(
            UUID id,
            VehiclePanel panel,
            DamageType damageType,
            DamageSeverity severity,
            String slot,
            BigDecimal boxX,
            BigDecimal boxY,
            BigDecimal boxWidth,
            BigDecimal boxHeight,
            BigDecimal confidence,
            BigDecimal costMin,
            BigDecimal costMax,
            String currency,
            FindingSource source,
            FindingStatus status,
            String notes) {
    }

    public record Alert(
            UUID id,
            AlertCode code,
            AlertSeverity severity,
            boolean fraudSignal,
            boolean blocking,
            String detail,
            AlertStatus status,
            String resolvedBy,
            Instant resolvedAt,
            String resolutionNote) {
    }

    public record Readings(
            Integer odometerKm,
            BigDecimal odometerConfidence,
            ReadingSource odometerSource,
            Integer declaredMileage,
            Integer priorConfirmedMaxKm,
            Integer priorDeclaredMaxKm,
            String vinObserved,
            BigDecimal vinConfidence,
            MatchResult vinMatch,
            String registryVin,
            String plateObserved,
            BigDecimal plateConfidence,
            MatchResult plateMatch,
            String registryPlate,
            String colorObserved,
            BigDecimal colorConfidence,
            MatchResult colorMatch,
            String registryColor) {
    }

    public record AiView(
            UUID inferenceId,
            String provider,
            String model,
            String promptVersion,
            BigDecimal confidence,
            Instant analyzedAt) {
    }

    /**
     * Analyst view (BACKOFFICE, ADMIN).
     */
    public record ReviewDetail(
            Inspection inspection,
            String brand,
            String model,
            String year,
            List<ReviewPhoto> photos,
            List<Finding> findings,
            List<Alert> alerts,
            Readings readings,
            List<ChecklistResult> checklistResults,
            List<Obd> obdCodes,
            AiView ai,
            InspectionLevel proposedLevel,
            InspectionLevel maxLevel,
            List<String> reviewReasons,
            String reviewer,
            String decisionNotes,
            UUID sellerId,
            UUID checkedInBy) {
    }
}
