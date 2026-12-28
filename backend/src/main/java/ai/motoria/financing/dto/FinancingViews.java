package ai.motoria.financing.dto;

import ai.motoria.financing.domain.CapacityResult;
import ai.motoria.financing.domain.CreditApplicationStatus;
import ai.motoria.financing.domain.EmploymentType;
import ai.motoria.financing.domain.InsuranceMode;
import ai.motoria.financing.domain.LeadStatus;
import ai.motoria.financing.domain.LoanProduct.Issue;
import ai.motoria.financing.domain.ProductKind;
import ai.motoria.financing.domain.QualificationReason;
import ai.motoria.financing.domain.RateType;
import ai.motoria.financing.domain.ReferenceRateCode;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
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

/** Requests and views of the credit study (add-estudio-crediticio). Amounts travel as numbers, rates in percent. */
public final class FinancingViews {

    private FinancingViews() {
    }

    // ---------- banks and their conditions ----------

    public record BankRequest(
            @NotBlank @Size(max = 120) String name,
            @Email @Size(max = 254) String contactEmail,
            @Size(max = 300) @Pattern(regexp = "^https://\\S+$") String website,
            Boolean active) {
    }

    public record OperatorRequest(@NotBlank @Email @Size(max = 254) String email) {
    }

    public record ProductRequest(
            @NotBlank @Size(max = 120) String name,
            @NotNull @Pattern(regexp = "CRC|USD") String currency,
            @NotNull @DecimalMin("0") @DecimalMax("60") @Digits(integer = 3, fraction = 3) BigDecimal annualRate,
            @NotNull RateType rateType,
            @NotNull @DecimalMin("0") @DecimalMax("99.99") @Digits(integer = 3, fraction = 2) BigDecimal minDownPaymentPct,
            @Min(1) @Max(120) int minTermMonths,
            @Min(1) @Max(120) int maxTermMonths,
            @NotNull @DecimalMin("1") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal maxDebtRatioPct,
            @DecimalMin("0") @DecimalMax("10") @Digits(integer = 2, fraction = 2) BigDecimal originationFeePct,
            @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal minAmount,
            @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal maxAmount,
            @Min(0) @Max(40) Integer maxVehicleAgeYears,
            @Min(0) @Max(240) Integer minEmploymentMonths,
            Boolean active,
            @Size(max = 500) String notes,
            ProductKind kind,
            // add-comparador-credito D1: what the comparison shows.
            @Min(1) @Max(30) Integer fixedRateYears,
            ReferenceRateCode referenceRate,
            @DecimalMin("0") @DecimalMax("30") @Digits(integer = 2, fraction = 3) BigDecimal referenceMargin,
            Boolean transferIncluded,
            InsuranceMode insurance,
            @DecimalMin("0") @DecimalMax("20") @Digits(integer = 2, fraction = 2) BigDecimal prepaymentPenaltyPct,
            @Min(1) @Max(30) Integer prepaymentPenaltyYears,
            @DecimalMin("0") @DecimalMax("50") @Digits(integer = 2, fraction = 2) BigDecimal purchaseOptionPct,
            LocalDate validUntil) {

        @AssertTrue(message = "fixedRateYears applies to a FIXED rate and needs referenceRate and referenceMargin")
        public boolean isFixedPeriodValid() {
            return fixedRateYears == null
                    || (rateType == RateType.FIXED && referenceRate != null && referenceMargin != null);
        }

        @AssertTrue(message = "referenceMargin needs referenceRate")
        public boolean isMarginValid() {
            return referenceMargin == null || referenceRate != null;
        }

        @AssertTrue(message = "prepaymentPenaltyYears needs a prepaymentPenaltyPct above zero")
        public boolean isPenaltyValid() {
            return prepaymentPenaltyYears == null || (prepaymentPenaltyPct != null && prepaymentPenaltyPct.signum() > 0);
        }

        @AssertTrue(message = "purchaseOptionPct applies only to a LEASING")
        public boolean isPurchaseOptionValid() {
            return purchaseOptionPct == null || kind == ProductKind.LEASING;
        }

        @AssertTrue(message = "maxTermMonths must not be less than minTermMonths")
        public boolean isTermRangeValid() {
            return maxTermMonths >= minTermMonths;
        }

        @AssertTrue(message = "maxAmount must not be less than minAmount")
        public boolean isAmountRangeValid() {
            return minAmount == null || maxAmount == null || maxAmount.compareTo(minAmount) >= 0;
        }
    }

    public record ProductView(UUID id, UUID bankId, String bankName, String name, String currency,
                              BigDecimal annualRate, RateType rateType, BigDecimal minDownPaymentPct,
                              int minTermMonths, int maxTermMonths, BigDecimal maxDebtRatioPct,
                              BigDecimal originationFeePct, BigDecimal minAmount, BigDecimal maxAmount,
                              Integer maxVehicleAgeYears, Integer minEmploymentMonths, boolean active, String notes,
                              ProductKind kind, Integer fixedRateYears, ReferenceRateCode referenceRate,
                              BigDecimal referenceMargin, boolean transferIncluded, InsuranceMode insurance,
                              BigDecimal prepaymentPenaltyPct, Integer prepaymentPenaltyYears,
                              BigDecimal purchaseOptionPct, Instant conditionsUpdatedAt, LocalDate validUntil) {
    }

    public record OperatorView(UUID userId, String email, Instant addedAt) {
    }

    public record BankView(UUID id, String name, String contactEmail, String website, boolean active,
                           List<ProductView> products, List<OperatorView> operators) {
    }

    // ---------- buyer profile ----------

    public record ProfileRequest(
            @NotNull @Pattern(regexp = "CRC|USD") String currency,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 2) BigDecimal netMonthlyIncome,
            @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal otherMonthlyIncome,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal monthlyExpenses,
            @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal monthlyDebtPayments,
            @NotNull EmploymentType employmentType,
            @Min(0) @Max(600) int employmentMonths) {
    }

    public record ProfileView(String currency, BigDecimal netMonthlyIncome, BigDecimal otherMonthlyIncome,
                              BigDecimal monthlyExpenses, BigDecimal monthlyDebtPayments, EmploymentType employmentType,
                              int employmentMonths, BigDecimal totalIncome, BigDecimal freeMonthly, Instant updatedAt) {
    }

    /**
     * @param profile       null until the buyer fills it in
     * @param identityRank  a request needs 2 (verified identity)
     * @param bankConsent   a request needs the consent "share with financial entities"
     */
    public record MyFinancialProfile(ProfileView profile, int identityRank, boolean bankConsent) {
    }

    // ---------- simulation ----------

    /**
     * @param price price typed by the buyer, in the listing currency; required (and only read) when the listing has
     *              «Precio a consultar»
     */
    public record SimulationRequest(
            @NotNull UUID listingId,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal downPayment,
            @Min(1) @Max(120) int termMonths,
            @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 2) BigDecimal price) {

        public SimulationRequest(UUID listingId, BigDecimal downPayment, int termMonths) {
            this(listingId, downPayment, termMonths, null);
        }
    }

    /**
     * @param suggestedDownPayment with EXCEEDS: the down payment that brings the installment within budget at this term
     *                             (in the product currency), or null when no down payment is enough
     */
    public record CapacityView(CapacityResult result, BigDecimal maxPayment, BigDecimal debtRatioPct,
                               BigDecimal maxDebtRatioPct, BigDecimal freeAfterPct, BigDecimal maxLoan,
                               BigDecimal suggestedDownPayment) {
    }

    /** One bank product applied to the car. Amounts are in the product currency. */
    public record SimulationOption(UUID productId, UUID bankId, String bankName, String productName, String currency,
                                   BigDecimal annualRate, RateType rateType, BigDecimal price, BigDecimal downPayment,
                                   BigDecimal minDownPayment, BigDecimal loanAmount, int termMonths,
                                   int minTermMonths, int maxTermMonths, BigDecimal monthlyPayment,
                                   BigDecimal originationFee, BigDecimal totalInterest, BigDecimal totalPaid,
                                   List<Issue> issues, CapacityView capacity) {
    }

    /**
     * @param exchangeRate colones per dollar used to compare products in another currency (a reference, not the bank's)
     * @param hasProfile   false: the options carry no capacity; the buyer can fill in the profile to see it
     */
    public record SimulationView(UUID listingId, String vehicleTitle, Integer vehicleYear, BigDecimal price,
                                 String currency, BigDecimal downPayment, int termMonths, BigDecimal exchangeRate,
                                 boolean signedIn, boolean hasProfile, List<SimulationOption> options) {
    }

    public record ScheduleRow(int period, BigDecimal payment, BigDecimal interest, BigDecimal principal,
                              BigDecimal balance) {
    }

    public record ScheduleView(UUID productId, String currency, BigDecimal loanAmount, int termMonths,
                               BigDecimal annualRate, BigDecimal monthlyPayment, BigDecimal originationFee,
                               BigDecimal totalInterest, BigDecimal totalPaid, List<ScheduleRow> rows) {
    }

    // ---------- requests to banks ----------

    /**
     * @param price agreed price typed by the buyer, in the listing currency; required (and only read) when the listing
     *              has «Precio a consultar»
     */
    public record ApplicationRequest(
            @NotNull UUID listingId,
            @NotNull UUID productId,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal downPayment,
            @Min(1) @Max(120) int termMonths,
            @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 2) BigDecimal price) {

        public ApplicationRequest(UUID listingId, UUID productId, BigDecimal downPayment, int termMonths) {
            this(listingId, productId, downPayment, termMonths, null);
        }
    }

    /**
     * What the buyer sees of a request. Amounts in the loan currency. {@code lead} (qualification and acceptance) is
     * filled only for the bank; the buyer never sees remunerations.
     */
    public record ApplicationView(UUID id, UUID listingId, UUID bankId, String bankName, String productName,
                                  String vehicleTitle, Integer vehicleYear, String currency, BigDecimal vehiclePrice,
                                  BigDecimal downPayment, BigDecimal loanAmount, int termMonths,
                                  BigDecimal annualRate, BigDecimal monthlyPayment, BigDecimal debtRatioPct,
                                  CapacityResult capacity, CreditApplicationStatus status, String bankNote,
                                  BigDecimal offeredRate, Integer offeredTermMonths, BigDecimal offeredAmount,
                                  Instant sentAt, Instant decidedAt, BigDecimal disbursedAmount,
                                  LocalDate formalizedOn, boolean includesInsurance, Instant cancelledAt,
                                  RemunerationViews.LeadView lead) {
    }

    public record BuyerContact(String fullName, String email, String phone) {
    }

    /** What the bank sees: the request plus the buyer's budget and, because they consented, how to reach them. */
    public record BankApplicationView(ApplicationView application, BigDecimal monthlyIncome,
                                      BigDecimal monthlyExpenses, BigDecimal monthlyDebtPayments,
                                      EmploymentType employmentType, int employmentMonths, int identityRank,
                                      BigDecimal freeAfterPct, BuyerContact buyer) {
    }

    public record DecisionRequest(
            @NotNull CreditApplicationStatus decision,
            @Size(max = 1000) String note,
            @DecimalMin("0") @DecimalMax("60") @Digits(integer = 3, fraction = 3) BigDecimal offeredRate,
            @Min(1) @Max(120) Integer offeredTermMonths,
            @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 2) BigDecimal offeredAmount) {
    }

    /** Backoffice oversight: no income or contact data. With the qualification and the bank's acceptance (D9, D11). */
    public record OversightItem(UUID id, String bankName, String vehicleTitle, String currency, BigDecimal loanAmount,
                                int termMonths, CapacityResult capacity, CreditApplicationStatus status,
                                Instant sentAt, Instant decidedAt, String motCode, boolean qualified,
                                List<QualificationReason> reasons, LeadStatus leadStatus, String leadNote,
                                String priorContactNote, String priorContactEvidence, BigDecimal disbursedAmount,
                                LocalDate formalizedOn, boolean includesInsurance) {
    }
}
