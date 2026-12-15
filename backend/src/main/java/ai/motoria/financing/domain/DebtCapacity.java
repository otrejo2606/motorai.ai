package ai.motoria.financing.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Debt capacity of a buyer for one loan product (add-estudio-crediticio D4). Two limits, the tighter one wins:
 * <ul>
 *     <li>debt ratio: all monthly debt payments, the new one included, may not pass the product's
 *     {@code maxDebtRatioPct} of the monthly income;</li>
 *     <li>budget: income minus living expenses minus current debts is what is left to pay a new installment.</li>
 * </ul>
 * Pure; amounts must already be in the same currency.
 */
public final class DebtCapacity {

    static final int TIGHT_SHARE_PCT = 85;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final MathContext MC = MathContext.DECIMAL64;

    private DebtCapacity() {
    }

    public record Budget(BigDecimal monthlyIncome, BigDecimal monthlyExpenses, BigDecimal monthlyDebtPayments) {
    }

    /**
     * @param maxPayment     the largest new installment the budget allows (zero when nothing is left)
     * @param debtRatioPct   all debt payments with the new installment, as percent of the income
     * @param freeAfterPct   what is left after expenses, debts and the new installment, as percent of the income
     */
    public record Evaluation(CapacityResult result, BigDecimal maxPayment, BigDecimal debtRatioPct,
                             BigDecimal freeAfterPct) {
    }

    public static BigDecimal maxPayment(Budget budget, BigDecimal maxDebtRatioPct) {
        BigDecimal income = budget.monthlyIncome();
        BigDecimal byRatio = income.multiply(maxDebtRatioPct, MC).divide(HUNDRED, MC)
                .subtract(budget.monthlyDebtPayments());
        BigDecimal byBudget = income.subtract(budget.monthlyExpenses()).subtract(budget.monthlyDebtPayments());
        BigDecimal max = byRatio.min(byBudget);
        return max.signum() <= 0 ? BigDecimal.ZERO.setScale(2) : max.setScale(2, RoundingMode.DOWN);
    }

    public static Evaluation evaluate(Budget budget, BigDecimal maxDebtRatioPct, BigDecimal newPayment) {
        BigDecimal income = budget.monthlyIncome();
        if (income.signum() <= 0) {
            throw new IllegalArgumentException("income must be positive");
        }
        BigDecimal max = maxPayment(budget, maxDebtRatioPct);
        BigDecimal ratio = budget.monthlyDebtPayments().add(newPayment).multiply(HUNDRED, MC)
                .divide(income, MC).setScale(2, RoundingMode.HALF_UP);
        BigDecimal free = income.subtract(budget.monthlyExpenses()).subtract(budget.monthlyDebtPayments())
                .subtract(newPayment).multiply(HUNDRED, MC).divide(income, MC).setScale(2, RoundingMode.HALF_UP);
        CapacityResult result;
        if (newPayment.compareTo(max) > 0) {
            result = CapacityResult.EXCEEDS;
        } else if (newPayment.multiply(HUNDRED).compareTo(max.multiply(BigDecimal.valueOf(TIGHT_SHARE_PCT))) > 0) {
            result = CapacityResult.TIGHT;
        } else {
            result = CapacityResult.FITS;
        }
        return new Evaluation(result, max, ratio, free);
    }
}
