package ai.motoria.financing.domain;

import java.math.BigDecimal;

/** The conditions a bank loads for one credit line (add-estudio-crediticio D2), and whether it is a leasing (D10). */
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
        ProductKind kind) {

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
