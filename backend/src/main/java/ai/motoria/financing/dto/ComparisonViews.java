package ai.motoria.financing.dto;

import ai.motoria.financing.domain.InsuranceMode;
import ai.motoria.financing.domain.LoanComparison.Reason;
import ai.motoria.financing.domain.LoanComparison.Sort;
import ai.motoria.financing.domain.ProductKind;
import ai.motoria.financing.domain.RateType;
import ai.motoria.financing.domain.ReferenceRateCode;
import ai.motoria.financing.dto.FinancingViews.CapacityView;
import jakarta.validation.Valid;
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

/** The credit comparison (add-comparador-credito). Amounts as numbers, rates in percent. */
public final class ComparisonViews {

    private ComparisonViews() {
    }

    /**
     * With a listing the price and the car's year come from it (converted to {@code currency}); without one the buyer
     * gives the price. The down payment as a percentage or an amount in {@code currency}; neither: 20 %.
     */
    public record ComparisonRequest(
            UUID listingId,
            @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 2) BigDecimal price,
            @NotNull @Pattern(regexp = "CRC|USD") String currency,
            @DecimalMin("0") @DecimalMax("95") @Digits(integer = 2, fraction = 2) BigDecimal downPaymentPct,
            @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal downPayment,
            @Min(1) @Max(120) int termMonths,
            @Min(1950) @Max(2100) Integer vehicleYear,
            Sort sort) {

        @AssertTrue(message = "price or listingId is required")
        public boolean isPriceKnown() {
            return listingId != null || price != null;
        }
    }

    /** What makes the product qualify: the form can recalculate with it. */
    public record SuggestionView(BigDecimal downPaymentPct, BigDecimal downPayment, int termMonths, String currency,
                                 BigDecimal monthlyPayment) {
    }

    public record YearView(int year, BigDecimal annualRate, BigDecimal monthlyPayment, BigDecimal paid,
                           BigDecimal interest, BigDecimal principal, BigDecimal balance, boolean estimated) {
    }

    /**
     * One product on the buyer's scenario. Amounts in the product currency.
     *
     * @param referenceValue      current value of the reference configured in the backoffice, or null
     * @param laterRate           estimated rate after the fixed period, or null when it does not switch in this term
     * @param laterMonthlyPayment estimated installment after the fixed period, or null
     * @param transferAdded       estimated transfer added to the total (zero when the bank includes it)
     * @param totalCost           installments + origination fee + transfer added + purchase option
     * @param capacity            only for a signed-in buyer with a financial profile
     */
    public record OfferView(UUID productId, UUID bankId, String bankName, String productName, ProductKind kind,
                            String currency, BigDecimal annualRate, RateType rateType, Integer fixedRateYears,
                            ReferenceRateCode referenceRate, BigDecimal referenceMargin, BigDecimal referenceValue,
                            BigDecimal laterRate, BigDecimal minDownPaymentPct, int minTermMonths, int maxTermMonths,
                            BigDecimal minAmount, BigDecimal maxAmount, Integer maxVehicleAgeYears,
                            Integer minEmploymentMonths, BigDecimal originationFeePct, boolean transferIncluded,
                            InsuranceMode insurance, BigDecimal prepaymentPenaltyPct, Integer prepaymentPenaltyYears,
                            BigDecimal purchaseOptionPct, String notes, Instant conditionsUpdatedAt,
                            LocalDate validUntil, BigDecimal price, BigDecimal downPayment, BigDecimal loanAmount,
                            int termMonths, BigDecimal monthlyPayment, BigDecimal laterMonthlyPayment,
                            BigDecimal installmentsTotal, BigDecimal totalInterest, BigDecimal originationFee,
                            BigDecimal transferAdded, BigDecimal purchaseOption, BigDecimal totalCost,
                            boolean qualifies, List<Reason> reasons, SuggestionView suggestion,
                            boolean lowestTotalCost, List<YearView> years, CapacityView capacity) {
    }

    /** Estimated transfer of the car, in colones, with its parts (D4). */
    public record TransferView(BigDecimal base, BigDecimal notaryFees, BigDecimal notaryVat, BigDecimal transferTax,
                               BigDecimal registryAndStamps, BigDecimal total, LocalDate tariffValidFrom,
                               String tariffSource) {
    }

    /**
     * @param listingDownPayment the down payment in the listing currency (rounded up), to send a request; null without
     *                           a listing
     * @param savings            most expensive minus cheapest total cost among the qualifying offers
     * @param conditionsUpdatedAt the latest date a compared bank updated its conditions
     */
    public record ComparisonView(UUID listingId, String vehicleTitle, Integer vehicleYear, String listingCurrency,
                                 BigDecimal listingDownPayment, String currency, BigDecimal price,
                                 BigDecimal downPayment, BigDecimal downPaymentPct, BigDecimal loanAmount,
                                 int termMonths, Sort sort, BigDecimal exchangeRate, TransferView transfer,
                                 int qualifyingCount, int offerCount, int transferIncludedCount,
                                 BigDecimal lowestMonthlyPayment, BigDecimal savings, Instant conditionsUpdatedAt,
                                 boolean signedIn, boolean hasProfile, List<OfferView> offers) {
    }

    // ---------- backoffice: reference rates and transfer tariff ----------

    public record ReferenceRateView(ReferenceRateCode code, BigDecimal rate, LocalDate asOf, String source,
                                    Instant updatedAt) {
    }

    public record ReferenceRateRequest(
            @NotNull @DecimalMin("0") @DecimalMax("60") @Digits(integer = 3, fraction = 3) BigDecimal rate,
            @NotNull LocalDate asOf,
            @Size(max = 200) String source) {
    }

    public record BracketView(
            @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 2) BigDecimal upTo,
            @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 3) BigDecimal pct) {
    }

    public record TransferTariffRequest(
            @NotNull LocalDate validFrom,
            @NotBlank @Size(max = 500) String source,
            @NotNull @Size(min = 1, max = 10) List<@Valid @NotNull BracketView> brackets,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal minFee,
            @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal vatPct,
            @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal transferTaxPct,
            @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 3) BigDecimal registryPct,
            @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal registryFixed,
            @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal stampsFixed,
            @Size(max = 1000) String notes) {
    }

    public record TransferTariffView(UUID id, LocalDate validFrom, String source, List<BracketView> brackets,
                                     BigDecimal minFee, BigDecimal vatPct, BigDecimal transferTaxPct,
                                     BigDecimal registryPct, BigDecimal registryFixed, BigDecimal stampsFixed,
                                     String notes, boolean current, Instant updatedAt) {
    }
}
