package ai.motoria.financing.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * What a credit costs over its whole term (add-comparador-credito D2): French amortization at the initial rate and, when
 * the product switches to its reference after a fixed period, the remaining balance re-amortized at the estimated rate
 * over the remaining months. A leasing with a purchase option amortizes down to that residual, paid at the end. Pure; the
 * last installment absorbs the rounding.
 */
public final class LoanCostEstimate {

    private static final MathContext MC = MathContext.DECIMAL128;
    private static final BigDecimal TWELVE_HUNDRED = BigDecimal.valueOf(1200);

    private LoanCostEstimate() {
    }

    /**
     * One year of the summarized table.
     *
     * @param monthlyPayment the installment of the year's first month
     * @param estimated      the rate of the year is an estimate (reference plus margin, or a variable rate)
     */
    public record YearRow(int year, BigDecimal annualRate, BigDecimal monthlyPayment, BigDecimal paid,
                          BigDecimal interest, BigDecimal principal, BigDecimal balance, boolean estimated) {
    }

    /**
     * @param laterPayment      installment once the reference applies, or null when the rate does not switch
     * @param installmentsTotal sum of every monthly installment (without the residual)
     * @param residual          what is left to pay at the end (the leasing's purchase option), zero for a loan
     */
    public record Result(BigDecimal initialPayment, BigDecimal laterPayment, BigDecimal installmentsTotal,
                         BigDecimal totalInterest, BigDecimal residual, List<YearRow> years) {
    }

    /**
     * @param switchAfterMonths months at {@code initialRate}; null when it holds the whole term
     * @param laterRate         annual rate after the switch (required with {@code switchAfterMonths})
     * @param residual          balance left at the end, or null/zero; capped to the loan
     * @param initialEstimated  the initial rate itself is an estimate (a variable rate from the start)
     */
    public static Result estimate(BigDecimal loan, int termMonths, BigDecimal initialRate, Integer switchAfterMonths,
                                  BigDecimal laterRate, BigDecimal residual, boolean initialEstimated) {
        if (termMonths < 1 || termMonths > 120) {
            throw new IllegalArgumentException("term must be between 1 and 120 months");
        }
        BigDecimal balance = loan.setScale(2, RoundingMode.HALF_UP);
        BigDecimal rest = residual == null ? BigDecimal.ZERO.setScale(2)
                : residual.max(BigDecimal.ZERO).min(balance).setScale(2, RoundingMode.HALF_UP);
        boolean switches = switchAfterMonths != null && laterRate != null && switchAfterMonths < termMonths;

        BigDecimal rate = initialRate;
        BigDecimal payment = payment(balance, rest, rate, termMonths);
        BigDecimal initialPayment = payment;
        BigDecimal laterPayment = null;
        boolean estimated = initialEstimated;

        BigDecimal installments = BigDecimal.ZERO.setScale(2);
        BigDecimal totalInterest = BigDecimal.ZERO.setScale(2);
        List<YearRow> years = new ArrayList<>();
        BigDecimal yearPaid = BigDecimal.ZERO;
        BigDecimal yearInterest = BigDecimal.ZERO;
        BigDecimal yearPrincipal = BigDecimal.ZERO;
        BigDecimal yearPayment = null;
        for (int month = 1; month <= termMonths; month++) {
            if (switches && month == switchAfterMonths + 1) {
                rate = laterRate;
                estimated = true;
                payment = payment(balance, rest, rate, termMonths - switchAfterMonths);
                laterPayment = payment;
            }
            BigDecimal interest = balance.multiply(rate.divide(TWELVE_HUNDRED, MC), MC)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal principal = payment.subtract(interest);
            BigDecimal installment = payment;
            BigDecimal amortizable = balance.subtract(rest);
            if (month == termMonths || principal.compareTo(amortizable) > 0) {
                principal = amortizable;
                installment = principal.add(interest);
            }
            balance = balance.subtract(principal);
            if (yearPayment == null) {
                yearPayment = installment;
            }
            yearPaid = yearPaid.add(installment);
            yearInterest = yearInterest.add(interest);
            yearPrincipal = yearPrincipal.add(principal);
            installments = installments.add(installment);
            totalInterest = totalInterest.add(interest);
            if (month % 12 == 0 || month == termMonths) {
                years.add(new YearRow((month + 11) / 12, rate, yearPayment, yearPaid, yearInterest, yearPrincipal,
                        balance, estimated));
                yearPaid = BigDecimal.ZERO;
                yearInterest = BigDecimal.ZERO;
                yearPrincipal = BigDecimal.ZERO;
                yearPayment = null;
            }
        }
        return new Result(initialPayment, laterPayment, installments, totalInterest, rest, List.copyOf(years));
    }

    /** Installment that brings {@code balance} down to {@code residual} in {@code months}. */
    static BigDecimal payment(BigDecimal balance, BigDecimal residual, BigDecimal annualRate, int months) {
        BigDecimal r = annualRate.divide(TWELVE_HUNDRED, MC);
        BigDecimal presentResidual = residual.signum() == 0 ? BigDecimal.ZERO
                : residual.divide(BigDecimal.ONE.add(r).pow(months, MC), MC);
        BigDecimal amortized = balance.subtract(presentResidual).max(BigDecimal.ZERO);
        return Amortization.payment(amortized, annualRate, months);
    }
}
