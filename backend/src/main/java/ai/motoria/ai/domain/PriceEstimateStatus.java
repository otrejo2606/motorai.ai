package ai.motoria.ai.domain;

/**
 * Outcome of a fair price estimate (add-comparador-precio, design D4). Only ESTIMATED and LOW_CONFIDENCE carry a range,
 * and always with its confidence; the other two never show a figure.
 */
public enum PriceEstimateStatus {
    /** At least the minimum of own comparables. */
    ESTIMATED,
    /** Fewer own comparables than the minimum, completed with reference prices: shown as "low confidence". */
    LOW_CONFIDENCE,
    /** Fewer own comparables than the minimum and no reference price: no range. */
    INSUFFICIENT_DATA,
    /** No comparable and no reference price, or the listing lacks brand or model: no range. */
    NO_DATA;

    public boolean hasRange() {
        return this == ESTIMATED || this == LOW_CONFIDENCE;
    }
}
