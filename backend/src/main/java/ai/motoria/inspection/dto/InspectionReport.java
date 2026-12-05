package ai.motoria.inspection.dto;

import ai.motoria.inspection.domain.ChecklistCategory;
import ai.motoria.inspection.domain.ChecklistOutcome;
import ai.motoria.inspection.domain.DamageSeverity;
import ai.motoria.inspection.domain.DamageType;
import ai.motoria.inspection.domain.FindingSource;
import ai.motoria.inspection.domain.InspectionLevel;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.inspection.domain.MatchResult;
import ai.motoria.inspection.domain.VehiclePanel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Inspection report for the buyer (base requirement "Informe explicable y reutilizable", F2 design D8). It never
 * carries owner data, the VIN, the plate nor fraud alerts.
 *
 * @param odometerStatus CONSISTENT, INCONSISTENT or UNREADABLE
 */
public record InspectionReport(
        UUID inspectionId,
        InspectionStatus status,
        InspectionLevel level,
        UUID certificationId,
        String certificationStatus,
        boolean certificationValid,
        Instant issuedAt,
        Instant validUntil,
        InspectionMode mode,
        Partner partner,
        boolean partnerSeal,
        Instant analyzedAt,
        Instant decidedAt,
        boolean reviewedByAnalyst,
        Model model,
        Vehicle vehicle,
        List<Photo> photos,
        List<Finding> findings,
        BigDecimal totalCostMin,
        BigDecimal totalCostMax,
        String currency,
        Integer odometerKm,
        String odometerStatus,
        MatchResult vinMatch,
        MatchResult plateMatch,
        MatchResult colorMatch,
        List<ChecklistLine> checklist,
        List<Obd> obdCodes) {

    public record Partner(
            String name,
            String kind,
            String province) {
    }

    public record Model(
            String provider,
            String model,
            String promptVersion) {
    }

    public record Vehicle(
            String brand,
            String model,
            String year) {
    }

    public record Photo(
            String slot,
            String publicUrl) {
    }

    public record Finding(
            VehiclePanel panel,
            DamageType damageType,
            DamageSeverity severity,
            String slot,
            BigDecimal boxX,
            BigDecimal boxY,
            BigDecimal boxWidth,
            BigDecimal boxHeight,
            BigDecimal costMin,
            BigDecimal costMax,
            FindingSource source) {
    }

    public record ChecklistLine(
            String code,
            String labelKey,
            ChecklistCategory category,
            ChecklistOutcome result,
            String notes) {
    }

    public record Obd(
            String code,
            String description) {
    }
}
