package ai.motoria.financing.dto;

import ai.motoria.financing.domain.CommissionKind;
import ai.motoria.financing.domain.LeadStatus;
import ai.motoria.financing.domain.ProductKind;
import ai.motoria.financing.domain.QualificationReason;
import ai.motoria.financing.domain.RemunerationMode;
import ai.motoria.financing.domain.SettlementStatus;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Qualified requests, the bank's acceptance and formalization, the remuneration agreement of each bank and the monthly
 * settlements (add-estudio-crediticio D9 to D13). Remuneration amounts are in USD and never reach the buyer.
 */
public final class RemunerationViews {

    private RemunerationViews() {
    }

    // ---------- lead (bank portal and backoffice; never the buyer) ----------

    /**
     * @param reasons              why the request is not qualified (empty when it is)
     * @param priorContactDeadline until when the bank can document a prior contact
     */
    public record LeadView(String motCode, ProductKind productKind, boolean qualified,
                           List<QualificationReason> reasons, LeadStatus leadStatus, String leadNote,
                           Instant leadDecidedAt, Instant attributionUntil, String priorContactNote,
                           String priorContactEvidence, Instant priorContactAt, Instant priorContactDeadline) {
    }

    /** ACCEPTED, or REJECTED with the reason why it is not a qualified request. */
    public record LeadDecisionRequest(@NotNull LeadStatus decision, @Size(max = 1000) String note) {

        @AssertTrue(message = "decision must be ACCEPTED or REJECTED, and a rejection needs the reason")
        public boolean isDecisionValid() {
            return decision == LeadStatus.ACCEPTED
                    || (decision == LeadStatus.REJECTED && note != null && !note.isBlank());
        }
    }

    public record PriorContactRequest(
            @NotBlank @Size(max = 1000) String note,
            @NotBlank @Size(max = 500) @Pattern(regexp = "^https?://\\S+$") String evidenceUrl) {
    }

    public record FormalizationRequest(
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 2)
            BigDecimal disbursedAmount,
            @NotNull LocalDate formalizedOn,
            Boolean includesInsurance) {
    }

    public record CancellationRequest(@Size(max = 1000) String note) {
    }

    // ---------- agreement ----------

    public record AgreementRequest(
            @NotNull RemunerationMode mode,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 8, fraction = 2) BigDecimal requestFee,
            @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("5") @Digits(integer = 2, fraction = 4)
            BigDecimal disbursementPct,
            @NotNull @DecimalMin("0.75") @DecimalMax("1") @Digits(integer = 2, fraction = 4) BigDecimal leasingPct,
            @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal minFee,
            @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal maxFee,
            @Min(1) @Max(365) Integer attributionDays,
            @Min(1) @Max(90) Integer priorContactDays,
            @NotNull LocalDate validFrom,
            LocalDate validUntil,
            Instant signedAt,
            Boolean active,
            @Size(max = 60) String reference,
            @Size(max = 1000) String notes) {

        @AssertTrue(message = "maxFee must not be less than minFee")
        public boolean isFeeRangeValid() {
            return minFee == null || maxFee == null || maxFee.compareTo(minFee) >= 0;
        }

        @AssertTrue(message = "validUntil must not be before validFrom")
        public boolean isValidityValid() {
            return validFrom == null || validUntil == null || !validUntil.isBefore(validFrom);
        }
    }

    /** @param payableNow signed, active and within its dates today */
    public record AgreementView(UUID id, UUID bankId, String bankName, RemunerationMode mode, BigDecimal requestFee,
                                BigDecimal disbursementPct, BigDecimal leasingPct, BigDecimal minFee,
                                BigDecimal maxFee, int attributionDays, int priorContactDays, LocalDate validFrom,
                                LocalDate validUntil, Instant signedAt, boolean active, String reference, String notes,
                                boolean payableNow) {
    }

    /** Reference values of the Plan maestro for a new agreement (configurable). */
    public record AgreementDefaults(BigDecimal requestFeeOpening, BigDecimal requestFeeTarget,
                                    BigDecimal requestFeeFloor, BigDecimal disbursementPct, BigDecimal leasingPct,
                                    BigDecimal minFee, BigDecimal maxFee, int attributionDays, int priorContactDays,
                                    BigDecimal exchangeRate) {
    }

    // ---------- settlements ----------

    public record CommissionLine(UUID id, UUID applicationId, String motCode, String vehicleTitle, Instant accruedAt,
                                 CommissionKind kind, RemunerationMode mode, BigDecimal baseAmount,
                                 String baseCurrency, BigDecimal baseUsd, BigDecimal exchangeRate, BigDecimal ratePct,
                                 BigDecimal grossAmount, BigDecimal advanceDeducted, BigDecimal amount) {
    }

    /** @param lines empty in the lists; filled in the detail */
    public record SettlementView(UUID id, UUID bankId, String bankName, String period, SettlementStatus status,
                                 String currency, BigDecimal totalAmount, int lineCount, Instant generatedAt,
                                 Instant sentAt, Instant reconciledAt, String reconciledBy, String reconcileNote,
                                 List<CommissionLine> lines) {
    }

    public record ReconcileRequest(@Size(max = 1000) String note) {
    }

    public record GenerateRequest(@NotNull @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$") String period) {
    }
}
