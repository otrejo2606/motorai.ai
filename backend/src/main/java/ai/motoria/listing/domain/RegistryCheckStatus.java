package ai.motoria.listing.domain;

/**
 * Registry check of a listing (add-publicacion-pagada): the registry (Credid) is queried once the publication is paid,
 * never before. It never blocks the publication; it confirms the data and tells whether the seller is the owner.
 */
public enum RegistryCheckStatus {
    /** The publication was not paid yet (or the listing predates the paid publication). */
    NOT_REQUESTED,
    /** Paid: the background job queries the registry. */
    PENDING,
    /** The registry answered and its data was applied. */
    DONE,
    /** The registry could not answer after every attempt: the listing keeps the seller data with low trust. */
    UNAVAILABLE
}
