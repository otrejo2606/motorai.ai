package ai.motoria.common.domain;

public enum ListingStatus {
    DRAFT,
    PENDING_REVIEW,
    PUBLISHED,
    /** Published but hidden because the seller did not confirm it is still for sale (add-captacion-mercado D1). */
    PAUSED,
    SOLD,
    EXPIRED,
    REJECTED
}
