package ai.motoria.financing.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * What a bank owes for a request (add-estudio-crediticio D12, Plan maestro «Cómo cobrar por cada solicitud»). Pure and
 * in USD:
 * <ul>
 *   <li>{@link RemunerationMode#PER_REQUEST}: the agreed fee when the bank accepts a qualified request.</li>
 *   <li>{@link RemunerationMode#PER_DISBURSEMENT}: the percentage of the disbursed amount (the leasing percentage for a
 *   leasing line) bounded by the minimum and maximum of the agreement, when the bank formalizes within the window,
 *   less any advance already accrued for the same request; never below zero.</li>
 * </ul>
 */
public final class CommissionCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    public record Terms(RemunerationMode mode, BigDecimal requestFee, BigDecimal disbursementPct,
                        BigDecimal leasingPct, BigDecimal minFee, BigDecimal maxFee) {
    }

    /** One accrual: the gross by the agreement, the advance discounted and what is finally owed. */
    public record Accrual(CommissionKind kind, BigDecimal ratePct, BigDecimal gross, BigDecimal advanceDeducted,
                          BigDecimal amount) {
    }

    private CommissionCalculator() {
    }

    /** Accrual when the bank accepts a qualified request: only with the per-request mode. */
    public static Optional<Accrual> onAccept(Terms terms) {
        if (terms.mode() != RemunerationMode.PER_REQUEST) {
            return Optional.empty();
        }
        BigDecimal fee = terms.requestFee().setScale(2, RoundingMode.HALF_UP);
        return Optional.of(new Accrual(CommissionKind.REQUEST_FEE, null, fee, ZERO, fee));
    }

    /**
     * Accrual when the bank formalizes: only with the per-disbursement mode.
     *
     * @param baseUsd  the amount disbursed (or financed, for a leasing) in USD
     * @param advance  what was already accrued for the same request (for example a fee per request accrued under an
     *                 earlier mode of the agreement)
     */
    public static Optional<Accrual> onFormalize(Terms terms, ProductKind kind, BigDecimal baseUsd, BigDecimal advance) {
        if (terms.mode() != RemunerationMode.PER_DISBURSEMENT || baseUsd == null || baseUsd.signum() <= 0) {
            return Optional.empty();
        }
        boolean leasing = kind == ProductKind.LEASING;
        BigDecimal pct = leasing ? terms.leasingPct() : terms.disbursementPct();
        BigDecimal gross = bounded(baseUsd.multiply(pct).divide(HUNDRED, 2, RoundingMode.HALF_UP), terms);
        BigDecimal deducted = advance == null || advance.signum() <= 0 ? ZERO
                : advance.min(gross).setScale(2, RoundingMode.HALF_UP);
        BigDecimal amount = gross.subtract(deducted).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        return Optional.of(new Accrual(leasing ? CommissionKind.LEASING_FEE : CommissionKind.DISBURSEMENT_FEE, pct,
                gross, deducted, amount));
    }

    static BigDecimal bounded(BigDecimal value, Terms terms) {
        BigDecimal result = value;
        if (terms.minFee() != null && result.compareTo(terms.minFee()) < 0) {
            result = terms.minFee();
        }
        if (terms.maxFee() != null && result.compareTo(terms.maxFee()) > 0) {
            result = terms.maxFee();
        }
        return result.setScale(2, RoundingMode.HALF_UP);
    }
}
