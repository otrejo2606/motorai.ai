package ai.motoria.financing.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * «¿Qué carro me alcanza?» (add-que-carro-me-alcanza): the most expensive car one loan product can finance for a
 * monthly installment the buyer can pay, a down payment and a term. The inverse of the comparison: from the budget to
 * the price. Pure; every amount must already be in the product currency.
 * <p>
 * The limits of the product apply the same way the comparison applies them: the term must be in the product range,
 * the loan is capped at {@code maxAmount} and must reach {@code minAmount}, and the down payment must be at least
 * {@code minDownPaymentPct} of the price (so the price cannot pass {@code down × 100 / minDownPaymentPct}). The
 * vehicle age rule is not checked: there is no car yet.
 */
public final class Affordability {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Affordability() {
    }

    /**
     * @param maxPrice       the most expensive car: down payment plus loan
     * @param loanAmount     the loan for that car
     * @param monthlyPayment the installment of that loan at the product's initial rate
     */
    public record Limit(BigDecimal maxPrice, BigDecimal loanAmount, BigDecimal monthlyPayment) {
    }

    /**
     * The oldest model year the product finances for this term: the inverse of the age rule of
     * {@link LoanProduct#issues}, where the age at the end of the loan (current year minus model year plus the years of
     * the term, rounded up) may not exceed the product maximum.
     *
     * @return null when the product has no age limit
     */
    public static Integer minModelYear(Integer maxVehicleAgeYears, int termMonths, int currentYear) {
        if (maxVehicleAgeYears == null) {
            return null;
        }
        return currentYear + (termMonths + 11) / 12 - maxVehicleAgeYears;
    }

    /**
     * @param monthlyPayment the largest installment the buyer can pay (typed, or the debt capacity of the profile)
     * @return empty when the product cannot finance anything with these values
     */
    public static Optional<Limit> forProduct(LoanProduct product, BigDecimal monthlyPayment, BigDecimal downPayment,
                                             int termMonths) {
        if (monthlyPayment == null || monthlyPayment.signum() <= 0 || downPayment == null || downPayment.signum() < 0
                || termMonths < product.getMinTermMonths() || termMonths > product.getMaxTermMonths()) {
            return Optional.empty();
        }
        BigDecimal down = downPayment.setScale(2, RoundingMode.HALF_UP);
        BigDecimal loan = Amortization.maxLoan(monthlyPayment, product.getAnnualRate(), termMonths);
        if (product.getMaxAmount() != null) {
            loan = loan.min(product.getMaxAmount());
        }
        BigDecimal price = down.add(loan);
        BigDecimal minDownPct = product.getMinDownPaymentPct();
        if (minDownPct != null && minDownPct.signum() > 0) {
            BigDecimal byDownPayment = down.multiply(HUNDRED).divide(minDownPct, 2, RoundingMode.DOWN);
            price = price.min(byDownPayment);
        }
        BigDecimal effectiveLoan = price.subtract(down).setScale(2, RoundingMode.DOWN);
        if (effectiveLoan.signum() <= 0
                || (product.getMinAmount() != null && effectiveLoan.compareTo(product.getMinAmount()) < 0)) {
            return Optional.empty();
        }
        BigDecimal payment = Amortization.payment(effectiveLoan, product.getAnnualRate(), termMonths);
        return Optional.of(new Limit(down.add(effectiveLoan), effectiveLoan, payment));
    }
}
