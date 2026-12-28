package ai.motoria.parts.domain;

/**
 * Movement of a store's account (add-marketplace-accesorios): SALE (+ what Motoria collected online), COMMISSION
 * (− Motoria's fee), REFUND (− a completed order refunded later) and COMMISSION_REVERSAL (+ the fee given back).
 */
public enum LedgerKind {
    SALE,
    COMMISSION,
    REFUND,
    COMMISSION_REVERSAL
}
