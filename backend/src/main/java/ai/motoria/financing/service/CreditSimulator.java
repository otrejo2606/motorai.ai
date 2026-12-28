package ai.motoria.financing.service;

import ai.motoria.financing.domain.Amortization;
import ai.motoria.financing.domain.CapacityResult;
import ai.motoria.financing.domain.DebtCapacity;
import ai.motoria.financing.domain.DebtCapacity.Budget;
import ai.motoria.financing.domain.DebtCapacity.Evaluation;
import ai.motoria.financing.domain.LoanProduct;
import ai.motoria.financing.dto.FinancingViews.CapacityView;
import ai.motoria.financing.dto.FinancingViews.SimulationOption;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Applies one product to a car (add-estudio-crediticio D4): the installment, the costs, the conditions not met and,
 * with a budget, the debt capacity. Pure; every amount must already be in the product currency.
 */
final class CreditSimulator {

    private CreditSimulator() {
    }

    /**
     * @param budget           the buyer's budget in the product currency, or null without a profile
     * @param employmentMonths null without a profile
     */
    static SimulationOption simulate(LoanProduct product, String bankName, BigDecimal price, BigDecimal downPayment,
                                     int termMonths, Integer vehicleYear, int currentYear, Budget budget,
                                     Integer employmentMonths) {
        BigDecimal down = downPayment.min(price).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal loan = price.subtract(down).setScale(2, RoundingMode.HALF_UP);
        int term = Math.max(1, Math.min(termMonths, 120));
        List<LoanProduct.Issue> issues = product.issues(price, down, term, vehicleYear, currentYear, employmentMonths);
        BigDecimal payment = Amortization.payment(loan, product.getAnnualRate(), term);
        Amortization.Schedule schedule = loan.signum() == 0 ? null
                : Amortization.schedule(loan, product.getAnnualRate(), term);
        BigDecimal totalInterest = schedule == null ? BigDecimal.ZERO.setScale(2) : schedule.totalInterest();
        BigDecimal fee = product.originationFee(loan);
        BigDecimal totalPaid = (schedule == null ? BigDecimal.ZERO : schedule.totalPaid()).add(fee);
        CapacityView capacity = budget == null ? null
                : capacity(product, price, term, payment, budget);
        return new SimulationOption(product.getId(), product.getBankId(), bankName, product.getName(),
                product.getCurrency(), product.getAnnualRate(), product.getRateType(), price, down,
                product.minDownPayment(price), loan, term, product.getMinTermMonths(), product.getMaxTermMonths(),
                payment, fee, totalInterest, totalPaid, issues, capacity);
    }

    static CapacityView capacity(LoanProduct product, BigDecimal price, int term, BigDecimal payment, Budget budget) {
        Evaluation evaluation = DebtCapacity.evaluate(budget, product.getMaxDebtRatioPct(), payment);
        BigDecimal maxLoan = Amortization.maxLoan(evaluation.maxPayment(), product.getAnnualRate(), term);
        BigDecimal suggested = null;
        if (evaluation.result() == CapacityResult.EXCEEDS) {
            BigDecimal needed = price.subtract(maxLoan).setScale(0, RoundingMode.CEILING);
            BigDecimal min = product.minDownPayment(price);
            suggested = needed.compareTo(price) >= 0 ? null : needed.max(min.setScale(0, RoundingMode.CEILING));
        }
        return new CapacityView(evaluation.result(), evaluation.maxPayment(), evaluation.debtRatioPct(),
                product.getMaxDebtRatioPct(), evaluation.freeAfterPct(), maxLoan, suggested);
    }
}
