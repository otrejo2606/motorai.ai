package ai.motoria.ai.domain;

/**
 * Factors that explain a fair price (add-comparador-precio, design D4). The first four move the price (their impact is a
 * signed fraction for this listing against the typical comparable); the rest only describe the data used.
 */
public enum PriceFactorCode {
    MILEAGE,
    YEAR,
    EQUIPMENT,
    DAMAGE,
    DAMAGE_UNKNOWN,
    OWN_COMPARABLES,
    SOLD_LAST_PRICE,
    REFERENCE_PRICES,
    MARKET_SUPPLY;

    public boolean movesPrice() {
        return this == MILEAGE || this == YEAR || this == EQUIPMENT || this == DAMAGE;
    }
}
