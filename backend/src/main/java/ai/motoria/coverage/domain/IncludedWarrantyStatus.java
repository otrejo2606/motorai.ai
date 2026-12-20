package ai.motoria.coverage.domain;

/**
 * Life of the warranty included in a certification (design D11). The coverage passes to the buyer only with the sale;
 * a certification that expires without a sale never activates it nor creates a premium.
 */
public enum IncludedWarrantyStatus {
    PENDING_PAYMENT,
    AWAITING_CERTIFICATION,
    ON_SALE,
    ACTIVE,
    EXPIRED_UNSOLD,
    CANCELLED;

    public boolean isOpen() {
        return this == PENDING_PAYMENT || this == AWAITING_CERTIFICATION || this == ON_SALE;
    }
}
