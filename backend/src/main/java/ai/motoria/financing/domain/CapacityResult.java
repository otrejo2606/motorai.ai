package ai.motoria.financing.domain;

/**
 * How a new installment fits the buyer's budget (add-estudio-crediticio D4). It informs the buyer and the bank; it
 * never approves or declines a loan.
 */
public enum CapacityResult {
    /** The installment fits with room to spare. */
    FITS,
    /** It fits, but uses more than {@value DebtCapacity#TIGHT_SHARE_PCT}% of what the budget allows. */
    TIGHT,
    /** The installment is more than the budget allows. */
    EXCEEDS
}
