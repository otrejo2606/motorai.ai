package ai.motoria.financing.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The conditions a bank publishes so that Motoria can compare its product (add-comparador-credito D1).
 *
 * @param fixedRateYears        years at the initial rate; then {@code referenceRate + referenceMargin}. Null: the rate
 *                              holds the whole term (FIXED) or is variable from the start (VARIABLE)
 * @param referenceRate         what a variable phase follows; required with {@code fixedRateYears} or a VARIABLE rate
 * @param referenceMargin       percentage points over the reference
 * @param transferIncluded      the bank includes the transfer (traspaso) in the credit
 * @param insurance             null when the bank did not declare it
 * @param prepaymentPenaltyPct  null or zero: no penalty for paying in advance
 * @param prepaymentPenaltyYears the penalty applies during the first N years; null: the whole term
 * @param purchaseOptionPct     leasing only: percentage of the price to keep the car at the end
 * @param validUntil            null: valid until the bank changes it
 */
public record ProductConditions(
        Integer fixedRateYears,
        ReferenceRateCode referenceRate,
        BigDecimal referenceMargin,
        boolean transferIncluded,
        InsuranceMode insurance,
        BigDecimal prepaymentPenaltyPct,
        Integer prepaymentPenaltyYears,
        BigDecimal purchaseOptionPct,
        LocalDate validUntil) {

    public static final ProductConditions NONE = new ProductConditions(null, null, null, false, null, null, null, null,
            null);
}
