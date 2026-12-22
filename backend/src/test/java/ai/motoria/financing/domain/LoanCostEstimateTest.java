package ai.motoria.financing.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-comparador-credito D2: the cost of a credit over its whole term. */
class LoanCostEstimateTest {

    private static final BigDecimal LOAN = new BigDecimal("14800000");

    @Test
    void withoutASwitchItIsTheFrenchSchedule() {
        LoanCostEstimate.Result result = LoanCostEstimate.estimate(LOAN, 72, new BigDecimal("11.75"), null, null,
                null, false);
        Amortization.Schedule schedule = Amortization.schedule(LOAN, new BigDecimal("11.75"), 72);
        assertEquals(schedule.monthlyPayment(), result.initialPayment());
        assertEquals(schedule.totalPaid(), result.installmentsTotal());
        assertEquals(schedule.totalInterest(), result.totalInterest());
        assertNull(result.laterPayment());
        assertEquals(6, result.years().size());
        assertEquals(0, result.years().get(5).balance().signum());
        assertFalse(result.years().get(0).estimated());
    }

    @Test
    void afterTheFixedPeriodTheBalanceIsReamortizedAtTheEstimatedRate() {
        LoanCostEstimate.Result result = LoanCostEstimate.estimate(LOAN, 72, new BigDecimal("9.25"), 36,
                new BigDecimal("8.53"), null, false);
        assertEquals(Amortization.payment(LOAN, new BigDecimal("9.25"), 72), result.initialPayment());
        // A lower rate afterwards lowers the installment.
        assertTrue(result.laterPayment().compareTo(result.initialPayment()) < 0);
        assertFalse(result.years().get(2).estimated());
        assertTrue(result.years().get(3).estimated());
        assertEquals(new BigDecimal("8.53"), result.years().get(3).annualRate());
        assertEquals(0, result.years().get(5).balance().signum());
        // Every colón of the loan is repaid.
        BigDecimal principal = result.years().stream().map(LoanCostEstimate.YearRow::principal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, LOAN.compareTo(principal));
    }

    @Test
    void aLeasingAmortizesDownToItsPurchaseOption() {
        BigDecimal residual = new BigDecimal("185000");
        LoanCostEstimate.Result result = LoanCostEstimate.estimate(LOAN, 72, new BigDecimal("10.5"), null, null,
                residual, true);
        assertEquals(new BigDecimal("185000.00"), result.residual());
        assertEquals(new BigDecimal("185000.00"), result.years().get(5).balance());
        assertTrue(result.initialPayment().compareTo(Amortization.payment(LOAN, new BigDecimal("10.5"), 72)) < 0);
        assertTrue(result.years().get(0).estimated());
    }
}
