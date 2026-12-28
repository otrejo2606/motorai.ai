package ai.motoria.listing.exception;

/**
 * Stable error codes of the listing module (the frontend translates them). Publication rule codes are in
 * {@link ai.motoria.listing.domain.ListingPublicationPolicy}.
 */
public final class ListingErrorCodes {

    public static final String LISTING_NOT_FOUND = "LISTING_NOT_FOUND";
    /** add-ubicacion-cercania: unknown canton or district, or a district of another canton. HTTP 400. */
    public static final String LISTING_PLACE_UNKNOWN = "LISTING_PLACE_UNKNOWN";
    /** add-ubicacion-cercania: the canton is not of the listing province. HTTP 400. */
    public static final String LISTING_PLACE_PROVINCE_MISMATCH = "LISTING_PLACE_PROVINCE_MISMATCH";
    /**
     * A NEW listing (sale wizard and POST /listings) must say its canton. HTTP 400. Existing listings without a canton
     * stay valid; editing them only shows a notice in the portal while the province does not change.
     */
    public static final String LISTING_CANTON_REQUIRED = "LISTING_CANTON_REQUIRED";
    public static final String LISTING_INVALID_STATE = "LISTING_INVALID_STATE";
    public static final String LISTING_ACCESS_DENIED = "LISTING_ACCESS_DENIED";
    public static final String LISTING_VEHICLE_NOT_FOUND = "LISTING_VEHICLE_NOT_FOUND";
    public static final String LISTING_ALREADY_EXISTS = "LISTING_ALREADY_EXISTS";
    public static final String LISTING_PHOTO_SLOT_UNKNOWN = "LISTING_PHOTO_SLOT_UNKNOWN";
    public static final String LISTING_PHOTO_INVALID = "LISTING_PHOTO_INVALID";
    public static final String LISTING_PHOTO_NOT_FOUND = "LISTING_PHOTO_NOT_FOUND";
    public static final String LISTING_PHOTO_CONFLICT = "LISTING_PHOTO_CONFLICT";
    /** Review of the photo angle by the analyst (add-captura-guiada-fotos). */
    public static final String LISTING_PHOTO_NOT_REVIEWABLE = "LISTING_PHOTO_NOT_REVIEWABLE";
    public static final String LISTING_PHOTO_REVIEW_REASON_REQUIRED = "LISTING_PHOTO_REVIEW_REASON_REQUIRED";
    public static final String LISTING_PHOTO_SELF_REVIEW_FORBIDDEN = "LISTING_PHOTO_SELF_REVIEW_FORBIDDEN";
    public static final String LISTING_SELF_REVIEW_FORBIDDEN = "LISTING_SELF_REVIEW_FORBIDDEN";
    public static final String LISTING_RETURN_REASON_REQUIRED = "LISTING_RETURN_REASON_REQUIRED";
    /** Declared equipment (add-caracteristicas-vehiculo): HTTP 400, details carry the offending codes. */
    public static final String LISTING_FEATURE_UNKNOWN = "LISTING_FEATURE_UNKNOWN";
    public static final String LISTING_FEATURE_DUPLICATED = "LISTING_FEATURE_DUPLICATED";
    public static final String LISTING_FEATURES_EXTRA_TOO_LONG = "LISTING_FEATURES_EXTRA_TOO_LONG";
    public static final String LISTING_FEATURE_NOT_APPLICABLE = "LISTING_FEATURE_NOT_APPLICABLE";
    /** Technical sheet (add-caracteristicas-vehiculo): HTTP 400, details carry the offending field names. */
    public static final String LISTING_SPEC_VALUE_UNKNOWN = "LISTING_SPEC_VALUE_UNKNOWN";
    public static final String LISTING_SPEC_OUT_OF_RANGE = "LISTING_SPEC_OUT_OF_RANGE";
    public static final String LISTING_SPEC_NOT_APPLICABLE = "LISTING_SPEC_NOT_APPLICABLE";
    /** Declared condition (add-busqueda-dinamica): HTTP 400, details carry the unknown code. */
    public static final String LISTING_CONDITION_UNKNOWN = "LISTING_CONDITION_UNKNOWN";
    public static final String LISTING_NEW_REQUIRES_DEALER = "LISTING_NEW_REQUIRES_DEALER";
    public static final String LISTING_NEW_MILEAGE_TOO_HIGH = "LISTING_NEW_MILEAGE_TOO_HIGH";
    /**
     * Public search (add-busqueda-dinamica): HTTP 400. Details carry {@code parameter=value} for unknown and invalid
     * values, the parameter name when a list is too long and the range name (price, year, mileage, displacement) when
     * a range is inverted.
     */
    public static final String LISTING_SEARCH_VALUE_UNKNOWN = "LISTING_SEARCH_VALUE_UNKNOWN";
    public static final String LISTING_SEARCH_VALUE_INVALID = "LISTING_SEARCH_VALUE_INVALID";
    public static final String LISTING_SEARCH_TOO_MANY_VALUES = "LISTING_SEARCH_TOO_MANY_VALUES";
    public static final String LISTING_SEARCH_RANGE_INVALID = "LISTING_SEARCH_RANGE_INVALID";
    /** Notarial transfer terms (add-citas-y-compraventa): HTTP 400 without the payer, 409 on an inactive listing. */
    public static final String LISTING_TRANSFER_PAYER_REQUIRED = "LISTING_TRANSFER_PAYER_REQUIRED";

    private ListingErrorCodes() {
    }

    // add-captacion-mercado
    public static final String LISTING_NOT_PAUSED = "LISTING_NOT_PAUSED";
    public static final String LISTING_PRICE_UNCHANGED = "LISTING_PRICE_UNCHANGED";
    public static final String AVAILABILITY_TOKEN_INVALID = "AVAILABILITY_TOKEN_INVALID";
    public static final String AVAILABILITY_TOKEN_EXPIRED = "AVAILABILITY_TOKEN_EXPIRED";
    public static final String SAVED_SEARCH_LIMIT = "SAVED_SEARCH_LIMIT";
    public static final String SAVED_SEARCH_INVALID = "SAVED_SEARCH_INVALID";
    public static final String SAVED_SEARCH_NOT_FOUND = "SAVED_SEARCH_NOT_FOUND";
    public static final String FAVORITE_LISTING_NOT_AVAILABLE = "FAVORITE_LISTING_NOT_AVAILABLE";
    public static final String IMPORT_TEXT_EMPTY = "IMPORT_TEXT_EMPTY";
    public static final String IMPORT_CSV_INVALID = "IMPORT_CSV_INVALID";
    public static final String IMPORT_CSV_TOO_LARGE = "IMPORT_CSV_TOO_LARGE";

    // add-publicacion-pagada
    public static final String LISTING_PAYMENT_NOT_AVAILABLE = "LISTING_PAYMENT_NOT_AVAILABLE";

    // add-integracion-omniabrain: rights of an agency according to its contract
    public static final String LISTING_AGENCY_CONTRACT_INACTIVE = "LISTING_AGENCY_CONTRACT_INACTIVE";
    public static final String LISTING_AGENCY_PLAN_LIMIT = "LISTING_AGENCY_PLAN_LIMIT";

    // add-plan-maestro-comercial: WhatsApp of the seller for one listing
    public static final String LISTING_INVALID_WHATSAPP = "LISTING_INVALID_WHATSAPP";
    public static final String LISTING_NO_WHATSAPP = "LISTING_NO_WHATSAPP";
    /** A buyer opened too many sellers' WhatsApp today (motoria.listing.whatsapp.daily-limit-per-user, HTTP 429). */
    public static final String LISTING_WHATSAPP_LIMIT = "LISTING_WHATSAPP_LIMIT";
    /** Redis did not answer: the daily WhatsApp limit cannot be checked, so the link is not given (503). */
    public static final String LISTING_WHATSAPP_LIMIT_UNAVAILABLE = "LISTING_WHATSAPP_LIMIT_UNAVAILABLE";
}
