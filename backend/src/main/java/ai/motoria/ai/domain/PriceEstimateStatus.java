package ai.motoria.ai.domain;

/**
 * Outcome of a fair price estimate (add-comparador-precio, design D4). Only ESTIMATED, REFERENCE_BASED and
 * LOW_CONFIDENCE carry a range, and always with its confidence; the other two never show a figure.
 */
public enum PriceEstimateStatus {
    /** At least the minimum of own comparables. */
    ESTIMATED,
    /**
     * Fewer own comparables than the minimum, but enough reference prices of the same model and year with a reasonable
     * dispersion (motoria.pricing.reference.medium-min and max-variation): the confidence reaches MEDIUM at most.
     */
    REFERENCE_BASED,
    /** Fewer own comparables than the minimum, completed with reference prices: shown as "low confidence". */
    LOW_CONFIDENCE,
    /** Fewer own comparables than the minimum and no reference price: no range. */
    INSUFFICIENT_DATA,
    /** No comparable and no reference price, or the listing lacks brand or model: no range. */
    NO_DATA;

    public boolean hasRange() {
        return this == ESTIMATED || this == REFERENCE_BASED || this == LOW_CONFIDENCE;
    }
}
