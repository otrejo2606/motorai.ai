package ai.motoria.parts.domain;

/**
 * Condition of a product (add-marketplace-accesorios). REFURBISHED needs a declared warranty; USED is only allowed in
 * the categories whose {@code conditions} include it (never safety parts or consumables).
 */
public enum ProductCondition {
    NEW,
    REFURBISHED,
    USED
}
