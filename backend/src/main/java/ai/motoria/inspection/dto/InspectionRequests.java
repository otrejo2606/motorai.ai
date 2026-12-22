package ai.motoria.inspection.dto;

import ai.motoria.common.port.ObdProtocol;
import ai.motoria.inspection.domain.AlertStatus;
import ai.motoria.inspection.domain.ChecklistCategory;
import ai.motoria.inspection.domain.ChecklistOutcome;
import ai.motoria.inspection.domain.DamageSeverity;
import ai.motoria.inspection.domain.DamageType;
import ai.motoria.inspection.domain.FailEffect;
import ai.motoria.inspection.domain.FindingStatus;
import ai.motoria.inspection.domain.InspectionLevel;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.domain.ObdCodeOrigin;
import ai.motoria.inspection.domain.ObdCodeStatus;
import ai.motoria.inspection.domain.VehiclePanel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Request bodies of the inspection API (F2 design D9).
 */
public final class InspectionRequests {

    private InspectionRequests() {
    }

    /**
     * @param acceptedFee the fee shown to the seller; required when a fee is configured for the mode
     */
    public record CreateInspection(
            @NotNull UUID listingId,
            @NotNull InspectionMode mode,
            @PositiveOrZero BigDecimal acceptedFee) {
    }

    /**
     * @param startsAt exact start of a free slot returned by GET /partners/{id}/availability
     */
    public record BookAppointment(
            @NotNull UUID partnerId,
            @NotNull Instant startsAt) {
    }

    /**
     * @param capturedAt device time of the capture (informative)
     */
    public record CapturePhoto(
            @NotNull UUID mediaId,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @Min(0) @Max(100000) Integer accuracyMeters,
            Instant capturedAt) {
    }

    public record ChecklistLine(
            @NotBlank @Pattern(regexp = "[A-Z_]{2,40}") String code,
            @NotNull ChecklistOutcome result,
            @Size(max = 500) String notes) {
    }

    /**
     * A code typed by the workshop (or kept from an imported report): OBD-II (P, B, C or U, a digit 0-3 and three hex
     * digits) or OBD-I (two to four digits). The status defaults to ACTIVE.
     */
    public record ObdLine(
            @NotBlank @Pattern(regexp = DTC_PATTERN) String code,
            @Size(max = 300) String description,
            ObdCodeStatus status,
            @Pattern(regexp = "[0-9A-Fa-f]{2}") String faultByte) {

        public ObdLine(String code, String description) {
            this(code, description, null, null);
        }
    }

    /** Trouble code accepted from the workshop, in any letter case: OBD-II or OBD-I. */
    public static final String DTC_PATTERN = "[PBCUpbcu][0-3][0-9A-Fa-f]{3}|[0-9]{2,4}";

    /**
     * The scanner report of any scanner: a file in base64 (CSV, TXT, PDF with or without text, or a photo JPG, PNG,
     * WEBP or HEIC of the scanner screen or of a printed report) or pasted text, one of both. {@code protocol}
     * corrects the protocol of the vehicle (null: by its make and year).
     */
    public record ObdReportInput(
            @Size(max = 200) String fileName,
            @Size(max = 7_200_000) String contentBase64,
            @Size(max = 200_000) String text,
            ObdProtocol protocol) {
    }

    /** A code of the report as the workshop confirmed it in the preview. */
    public record ObdImportLine(
            @NotBlank @Pattern(regexp = DTC_PATTERN) String code,
            @NotNull ObdCodeStatus status,
            @Pattern(regexp = "[0-9A-Fa-f]{2}") String faultByte,
            @Size(max = 300) String scannerDescription,
            ObdCodeOrigin origin) {
    }

    /**
     * Confirmation of an imported report: the same file or text of the preview and the codes as confirmed. An empty
     * list needs {@code noCodes = true} (the report shows a clean vehicle). The codes replace the inspection's list.
     */
    public record ConfirmObdReport(
            @NotNull @Valid ObdReportInput report,
            @NotNull @Size(max = 60) List<@Valid @NotNull ObdImportLine> codes,
            boolean noCodes) {
    }

    public record SaveChecklist(
            @NotNull @Size(max = 60) List<@Valid @NotNull ChecklistLine> items,
            @NotNull @Size(max = 40) List<@Valid @NotNull ObdLine> obdCodes) {
    }

    /**
     * Analyst corrections; a null field keeps the current value. The color is a family code (WHITE, BLACK, ...).
     */
    public record CorrectReadings(
            @Min(0) @Max(3000000) Integer odometerKm,
            @Pattern(regexp = "[A-Za-z0-9 -]{5,40}") String vin,
            @Pattern(regexp = "[A-Za-z0-9 -]{2,20}") String plate,
            @Pattern(regexp = "[A-Z]{3,10}") String color) {
    }

    public record AddFinding(
            @NotNull VehiclePanel panel,
            @NotNull DamageType damageType,
            @NotNull DamageSeverity severity,
            @Pattern(regexp = "[A-Z_]{2,30}") String slot,
            @Size(max = 500) String notes) {
    }

    public record ReviewFinding(
            @NotNull FindingStatus status) {
    }

    /**
     * @param note required to dismiss a fraud signal
     */
    public record ResolveAlert(
            @NotNull AlertStatus status,
            @Size(max = 500) String note) {
    }

    public record Approve(
            @NotNull InspectionLevel level,
            @Size(max = 1000) String notes) {
    }

    public record Reject(
            @NotBlank @Size(min = 5, max = 500) String reason) {
    }

    public record UpdateChecklistItem(
            @NotNull ChecklistCategory category,
            @NotNull Boolean required,
            @NotNull @Min(1) @Max(99) Integer order,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9._]{3,120}") String labelKey,
            @NotNull FailEffect failEffect,
            @NotNull Boolean active) {
    }
}
