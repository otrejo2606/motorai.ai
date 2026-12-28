package ai.motoria.ai.domain;

/**
 * Structured reasons of a recommendation (add-comparador-precio, design D7): decided by Motoria's rules, never by the
 * language model, which only words them. There is deliberately no reason about paid or featured placement.
 */
public enum RecommendationReason {
    PRICE_BELOW_RANGE(true, BuyerPriority.FAIR_PRICE),
    PRICE_WITHIN_RANGE(true, BuyerPriority.FAIR_PRICE),
    PRICE_ABOVE_RANGE(false, BuyerPriority.FAIR_PRICE),
    NO_FAIR_PRICE(false, null),
    CERTIFIED(true, BuyerPriority.CERTIFIED),
    NOT_INSPECTED(false, BuyerPriority.CERTIFIED),
    REGISTRY_VERIFIED(true, BuyerPriority.CERTIFIED),
    NO_DAMAGES_REPORTED(true, BuyerPriority.CERTIFIED),
    DAMAGES_REPORTED(false, BuyerPriority.CERTIFIED),
    LOW_MILEAGE(true, BuyerPriority.LOW_MILEAGE),
    HIGH_MILEAGE(false, BuyerPriority.LOW_MILEAGE),
    RECENT_YEAR(true, BuyerPriority.NEWER),
    OLD_YEAR(false, BuyerPriority.NEWER),
    BUDGET_HEADROOM(true, null),
    USAGE_MATCH(true, null),
    USAGE_MISMATCH(false, null),
    EQUIPMENT_MATCH(true, BuyerPriority.EQUIPMENT),
    MISSING_FEATURES(false, BuyerPriority.EQUIPMENT),
    FUEL_EFFICIENT(true, BuyerPriority.FUEL_ECONOMY);

    private final boolean favourable;
    private final BuyerPriority priority;

    RecommendationReason(boolean favourable, BuyerPriority priority) {
        this.favourable = favourable;
        this.priority = priority;
    }

    public boolean isFavourable() {
        return favourable;
    }

    /** Priority that boosts this reason; null when none. */
    public BuyerPriority priority() {
        return priority;
    }
}
