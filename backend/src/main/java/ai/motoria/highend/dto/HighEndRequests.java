package ai.motoria.highend.dto;

import ai.motoria.highend.domain.AdvisorRequestKind;
import ai.motoria.highend.domain.AdvisorRequestStatus;
import ai.motoria.highend.domain.DocumentKind;
import ai.motoria.highend.domain.DocumentStatus;
import ai.motoria.highend.domain.InspectionKind;
import ai.motoria.highend.domain.ItemOutcome;
import ai.motoria.highend.domain.RegistryMatch;
import ai.motoria.highend.domain.RestorationLevel;
import ai.motoria.highend.domain.SegmentOverride;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Requests of «Gama alta y colección» (add-gama-alta-coleccion). */
public final class HighEndRequests {

    private HighEndRequests() {
    }

    /** Seller: «Precio a consultar» and «Solo compradores verificados». */
    public record Options(boolean priceOnRequest, boolean verifiedBuyersOnly) {
    }

    /** Seller: marks (or unmarks) a collection vehicle with its data. */
    public record CollectionMark(
            boolean collection,
            @Size(max = 160) String engineDescription,
            Boolean engineOriginal,
            Boolean numbersMatching,
            @Size(max = 160) String gearboxDescription,
            Boolean gearboxOriginal,
            Boolean factoryPaint,
            @Size(max = 80) String paintColor,
            RestorationLevel restorationLevel,
            @Min(1900) @Max(2100) Integer restorationYear,
            @Size(max = 500) String conditionSummary,
            @Min(1) @Max(50) Integer ownersCount,
            @Size(max = 4000) String ownerStory) {
    }

    public record AddDocument(@NotNull DocumentKind kind, @NotBlank @Size(max = 160) String title,
                              @Size(max = 300) String detail) {
    }

    /** Buyer: «Hablar con asesor» or «Solicitar precio». */
    public record Ask(@NotNull AdvisorRequestKind kind, @Size(max = 500) String message) {
    }

    // ---------- Backoffice ----------

    public record Rules(
            @NotNull @Size(max = 200) List<@NotBlank @Size(max = 60) String> premiumMakes,
            @NotNull @Size(max = 300) List<@NotBlank @Size(max = 120) String> modelRules,
            @NotNull @Size(max = 200) List<@NotBlank @Size(max = 40) String> versionKeywords,
            boolean priceRuleEnabled,
            @NotNull @DecimalMin("1") BigDecimal priceThresholdCrc,
            @Min(10) @Max(100) int collectionMinAgeYears,
            @NotNull @DecimalMin("1") BigDecimal depositAmountCrc,
            @NotNull @DecimalMin("1") BigDecimal depositAmountUsd,
            @Min(1) @Max(60) int reservationDays,
            @Min(1) @Max(730) int inspectionValidDays,
            @Size(max = 1000) String legalNote) {
    }

    /** Manual inclusion or exclusion; {@code override} null clears it. */
    public record ManualDecision(SegmentOverride override, @Size(max = 500) String reason) {
    }

    public record CollectionReview(boolean approve, @Size(max = 500) String note) {
    }

    public record ChassisVinCheck(@NotNull RegistryMatch result) {
    }

    public record DocumentReview(@NotNull DocumentStatus status, @Size(max = 300) String note) {
    }

    public record Appraisal(
            @NotNull @DecimalMin("1") BigDecimal amount,
            @NotNull @DecimalMin("1") BigDecimal rangeMin,
            @NotNull @DecimalMin("1") BigDecimal rangeMax,
            @NotNull @Pattern(regexp = "CRC|USD") String currency,
            @NotNull LocalDate appraisedOn,
            UUID partnerId,
            @Size(max = 160) String partnerName,
            @Size(max = 1000) String notes) {
    }

    public record InspectionItem(@NotBlank @Size(max = 200) String label, @NotNull ItemOutcome outcome,
                                 @Size(max = 300) String note) {
    }

    public record Inspection(
            @NotNull InspectionKind kind,
            UUID partnerId,
            @Size(max = 160) String partnerName,
            @NotNull LocalDate inspectedOn,
            @Min(1) @Max(1000) int pointsChecked,
            @Size(max = 500) String summary,
            UUID inspectionId,
            @NotNull @Size(max = 40) List<@Valid @NotNull InspectionItem> items) {
    }

    public record HandleRequest(@NotNull AdvisorRequestStatus status, @Size(max = 500) String note) {
    }

    /** Refund or apply a deposit, always with a reason. */
    public record DepositDecision(@NotBlank @Size(max = 500) String reason) {
    }
}
