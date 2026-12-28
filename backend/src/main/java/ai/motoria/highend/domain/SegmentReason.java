package ai.motoria.highend.domain;

/** Why a listing entered «Gama alta». Shown only in the backoffice. */
public enum SegmentReason {
    /** The make is in the list of premium makes. */
    MAKE,
    /** A make and model rule (for example Toyota Land Cruiser). */
    MODEL,
    /** A sport or luxury word in the model, the catalog version or the title (AMG, RS, Raptor, Limited...). */
    VERSION,
    /** The price reaches the threshold (an extra route for generalist makes, never a requirement). */
    PRICE,
    /** The backoffice included it by hand. */
    MANUAL
}
