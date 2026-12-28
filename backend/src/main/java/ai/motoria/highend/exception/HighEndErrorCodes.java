package ai.motoria.highend.exception;

/** Error codes of «Gama alta y colección» (add-gama-alta-coleccion); the portal translates them. */
public final class HighEndErrorCodes {

    /** The listing does not exist or is not the caller's. HTTP 404. */
    public static final String HIGH_END_LISTING_NOT_FOUND = "HIGH_END_LISTING_NOT_FOUND";
    /** Buying actions (advisor, price, contact, deposit) need a published listing. HTTP 409. */
    public static final String HIGH_END_LISTING_NOT_PUBLISHED = "HIGH_END_LISTING_NOT_PUBLISHED";
    /** «Solo compradores verificados» or a deposit: the buyer's identity is not verified (LEVEL_2). HTTP 403. */
    public static final String HIGH_END_VERIFIED_BUYERS_ONLY = "HIGH_END_VERIFIED_BUYERS_ONLY";
    /** The vehicle is younger than the minimum age of a collection vehicle. HTTP 422. */
    public static final String HIGH_END_COLLECTION_TOO_RECENT = "HIGH_END_COLLECTION_TOO_RECENT";
    /** The listing is not an approved collection listing. HTTP 409. */
    public static final String HIGH_END_NOT_COLLECTION = "HIGH_END_NOT_COLLECTION";
    /** The listing is not high-end nor collection. HTTP 409. */
    public static final String HIGH_END_NOT_PREMIUM = "HIGH_END_NOT_PREMIUM";
    /** Another buyer reserved the listing (or is paying the deposit). HTTP 409. */
    public static final String HIGH_END_ALREADY_RESERVED = "HIGH_END_ALREADY_RESERVED";
    /** The seller cannot reserve or ask about their own listing. HTTP 409. */
    public static final String HIGH_END_OWN_LISTING = "HIGH_END_OWN_LISTING";
    /** The buyer already has a reservation waiting for its payment (one at a time). */
    public static final String HIGH_END_PENDING_RESERVATION = "HIGH_END_PENDING_RESERVATION";
    /** A reservation of the buyer closed without payment a short while ago: wait before reserving again. */
    public static final String HIGH_END_RESERVATION_COOLDOWN = "HIGH_END_RESERVATION_COOLDOWN";
    /** No payment provider is configured. HTTP 503. */
    public static final String HIGH_END_PAYMENTS_UNAVAILABLE = "HIGH_END_PAYMENTS_UNAVAILABLE";
    /** The deposit is not waiting for a decision. HTTP 409. */
    public static final String HIGH_END_DEPOSIT_NOT_DECIDABLE = "HIGH_END_DEPOSIT_NOT_DECIDABLE";
    /** The buyer already has an open request of that kind for the listing. HTTP 409. */
    public static final String HIGH_END_REQUEST_ALREADY_OPEN = "HIGH_END_REQUEST_ALREADY_OPEN";
    /** A field of the request is not valid (reason missing, range, partner...). HTTP 400. */
    public static final String HIGH_END_INVALID = "HIGH_END_INVALID";
    /** Unknown reservation, document or request. HTTP 404. */
    public static final String HIGH_END_NOT_FOUND = "HIGH_END_NOT_FOUND";

    private HighEndErrorCodes() {
    }
}
