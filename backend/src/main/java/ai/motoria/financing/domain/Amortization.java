package ai.motoria.financing.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * French amortization (fixed installment), the usual method of Costa Rican banks for vehicle loans
 * (add-estudio-crediticio D4). Pure: no clock, no database. Amounts are rounded to cents; the last installment absorbs
 * the rounding so the balance ends at exactly zero.
 */
public final class Amortization {

    private static final MathContext MC = MathContext.DECIMAL128;
    private static final BigDecimal TWELVE_HUNDRED = BigDecimal.valueOf(1200);

    private Amortization() {
    }

    public record Row(int period, BigDecimal payment, BigDecimal interest, BigDecimal principal, BigDecimal balance) {
    }

    public record Schedule(BigDecimal loanAmount, int termMonths, BigDecimal annualRate, BigDecimal monthlyPayment,
                           BigDecimal totalInterest, BigDecimal totalPaid, List<Row> rows) {
    }

    /** Monthly rate as a fraction, for an annual nominal rate in percent. */
    static BigDecimal monthlyRate(BigDecimal annualRatePct) {
        return annualRatePct.divide(TWELVE_HUNDRED, MC);
    }

    /** Fixed monthly installment: P·r / (1 − (1 + r)^−n); P / n when the rate is zero. */
    public static BigDecimal payment(BigDecimal loanAmount, BigDecimal annualRatePct, int termMonths) {
        requireValid(loanAmount, annualRatePct, termMonths);
        if (loanAmount.signum() == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        BigDecimal r = monthlyRate(annualRatePct);
        if (r.signum() == 0) {
            return loanAmount.divide(BigDecimal.valueOf(termMonths), 2, RoundingMode.HALF_UP);
        }
        BigDecimal growth = BigDecimal.ONE.add(r).pow(termMonths, MC);
        BigDecimal factor = r.multiply(growth, MC).divide(growth.subtract(BigDecimal.ONE), MC);
        return loanAmount.multiply(factor, MC).setScale(2, RoundingMode.HALF_UP);
    }

    /** The largest loan a given monthly installment can pay: the inverse of {@link #payment}. */
    public static BigDecimal maxLoan(BigDecimal monthlyPayment, BigDecimal annualRatePct, int termMonths) {
        requireValid(BigDecimal.ZERO, annualRatePct, termMonths);
        if (monthlyPayment.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        BigDecimal r = monthlyRate(annualRatePct);
        if (r.signum() == 0) {
            return monthlyPayment.multiply(BigDecimal.valueOf(termMonths)).setScale(2, RoundingMode.DOWN);
        }
        BigDecimal discount = BigDecimal.ONE.divide(BigDecimal.ONE.add(r).pow(termMonths, MC), MC);
        return monthlyPayment.multiply(BigDecimal.ONE.subtract(discount), MC).divide(r, MC)
                .setScale(2, RoundingMode.DOWN);
    }

    public static Schedule schedule(BigDecimal loanAmount, BigDecimal annualRatePct, int termMonths) {
        BigDecimal payment = payment(loanAmount, annualRatePct, termMonths);
        BigDecimal r = monthlyRate(annualRatePct);
        BigDecimal balance = loanAmount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalInterest = BigDecimal.ZERO;
        BigDecimal totalPaid = BigDecimal.ZERO;
        List<Row> rows = new ArrayList<>(termMonths);
        for (int period = 1; period <= termMonths; period++) {
            BigDecimal interest = balance.multiply(r, MC).setScale(2, RoundingMode.HALF_UP);
            BigDecimal principal = payment.subtract(interest);
            BigDecimal installment = payment;
            if (period == termMonths || principal.compareTo(balance) > 0) {
                principal = balance;
                installment = principal.add(interest);
            }
            balance = balance.subtract(principal);
            totalInterest = totalInterest.add(interest);
            totalPaid = totalPaid.add(installment);
            rows.add(new Row(period, installment, interest, principal, balance));
        }
        return new Schedule(loanAmount.setScale(2, RoundingMode.HALF_UP), termMonths, annualRatePct, payment,
                totalInterest, totalPaid, List.copyOf(rows));
    }

    private static void requireValid(BigDecimal amount, BigDecimal annualRatePct, int termMonths) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("amount must be zero or positive");
        }
        if (annualRatePct == null || annualRatePct.signum() < 0) {
            throw new IllegalArgumentException("annual rate must be zero or positive");
        }
        if (termMonths < 1 || termMonths > 120) {
            throw new IllegalArgumentException("term must be between 1 and 120 months");
        }
    }
}
