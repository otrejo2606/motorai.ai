package ai.motoria.financing.domain;

import java.math.BigDecimal;

/**
 * The conditions a bank loads for one credit line (add-estudio-crediticio D2), whether it is a leasing (D10) and what
 * it publishes for the comparison (add-comparador-credito D1; null keeps the product's current ones).
 */
public record LoanTerms(
        String name,
        String currency,
        BigDecimal annualRate,
        RateType rateType,
        BigDecimal minDownPaymentPct,
        int minTermMonths,
        int maxTermMonths,
        BigDecimal maxDebtRatioPct,
        BigDecimal originationFeePct,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        Integer maxVehicleAgeYears,
        Integer minEmploymentMonths,
        boolean active,
        String notes,
        ProductKind kind,
        ProductConditions conditions) {

    public LoanTerms(String name, String currency, BigDecimal annualRate, RateType rateType,
                     BigDecimal minDownPaymentPct, int minTermMonths, int maxTermMonths, BigDecimal maxDebtRatioPct,
                     BigDecimal originationFeePct, BigDecimal minAmount, BigDecimal maxAmount,
                     Integer maxVehicleAgeYears, Integer minEmploymentMonths, boolean active, String notes,
                     ProductKind kind) {
        this(name, currency, annualRate, rateType, minDownPaymentPct, minTermMonths, maxTermMonths, maxDebtRatioPct,
                originationFeePct, minAmount, maxAmount, maxVehicleAgeYears, minEmploymentMonths, active, notes, kind,
                null);
    }

    /** A loan (not a leasing) line. */
    public LoanTerms(String name, String currency, BigDecimal annualRate, RateType rateType,
                     BigDecimal minDownPaymentPct, int minTermMonths, int maxTermMonths, BigDecimal maxDebtRatioPct,
                     BigDecimal originationFeePct, BigDecimal minAmount, BigDecimal maxAmount,
                     Integer maxVehicleAgeYears, Integer minEmploymentMonths, boolean active, String notes) {
        this(name, currency, annualRate, rateType, minDownPaymentPct, minTermMonths, maxTermMonths, maxDebtRatioPct,
                originationFeePct, minAmount, maxAmount, maxVehicleAgeYears, minEmploymentMonths, active, notes,
                ProductKind.LOAN);
    }
}
