package ai.motoria.financing.domain;

import ai.motoria.financing.domain.DebtCapacity.Budget;
import ai.motoria.financing.domain.DebtCapacity.Evaluation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DebtCapacityTest {

    private static final BigDecimal FORTY = new BigDecimal("40");

    private static Budget budget(String income, String expenses, String debts) {
        return new Budget(new BigDecimal(income), new BigDecimal(expenses), new BigDecimal(debts));
    }

    @Test
    void theDebtRatioLimitsWhenTheBudgetHasRoom() {
        // 40% of 1 000 000 = 400 000, minus 100 000 of current debts.
        Budget budget = budget("1000000", "400000", "100000");
        assertEquals(new BigDecimal("300000.00"), DebtCapacity.maxPayment(budget, FORTY));
    }

    @Test
    void theBudgetLimitsWhenExpensesAreHigh() {
        // Only 100 000 left after expenses and debts, although the ratio would allow 300 000.
        Budget budget = budget("1000000", "800000", "100000");
        assertEquals(new BigDecimal("100000.00"), DebtCapacity.maxPayment(budget, FORTY));
    }

    @Test
    void nothingLeftMeansZero() {
        assertEquals(0, DebtCapacity.maxPayment(budget("500000", "600000", "0"), FORTY).signum());
    }

    @Test
    void classifiesTheInstallment() {
        Budget budget = budget("1000000", "400000", "100000");
        Evaluation fits = DebtCapacity.evaluate(budget, FORTY, new BigDecimal("200000"));
        assertEquals(CapacityResult.FITS, fits.result());
        assertEquals(new BigDecimal("30.00"), fits.debtRatioPct());
        assertEquals(new BigDecimal("30.00"), fits.freeAfterPct());
        assertEquals(CapacityResult.TIGHT, DebtCapacity.evaluate(budget, FORTY, new BigDecimal("280000")).result());
        assertEquals(CapacityResult.FITS, DebtCapacity.evaluate(budget, FORTY, new BigDecimal("255000")).result());
        assertEquals(CapacityResult.EXCEEDS, DebtCapacity.evaluate(budget, FORTY, new BigDecimal("300001")).result());
    }
}
