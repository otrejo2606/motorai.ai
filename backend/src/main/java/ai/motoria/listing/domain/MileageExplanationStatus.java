package ai.motoria.listing.domain;

/** What the analyst decided about the seller's explanation of a mileage difference. */
public enum MileageExplanationStatus {
    /** Sent by the seller, not reviewed yet. */
    PENDING,
    /** The analyst accepted it: the public reads «El vendedor explicó la diferencia» (never the text). */
    ACCEPTED,
    /** The analyst did not accept it: the inconsistency stays open. */
    REJECTED
}
