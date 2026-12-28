package ai.motoria.parts.exception;

/** Stable error codes of the marketplace «Accesorios y repuestos» (add-marketplace-accesorios). */
public final class PartsErrorCodes {

    public static final String PARTS_STORE_NOT_FOUND = "PARTS_STORE_NOT_FOUND";
    /** Commissions are money terms with the stores: only ADMIN sets them (HTTP 403). */
    public static final String PARTS_COMMISSION_ADMIN_ONLY = "PARTS_COMMISSION_ADMIN_ONLY";
    public static final String PARTS_NOT_STORE_OPERATOR = "PARTS_NOT_STORE_OPERATOR";
    public static final String PARTS_STORE_STATE = "PARTS_STORE_STATE";
    public static final String PARTS_STORE_INVALID = "PARTS_STORE_INVALID";
    public static final String PARTS_OPERATOR_TAKEN = "PARTS_OPERATOR_TAKEN";
    public static final String PARTS_USER_NOT_FOUND = "PARTS_USER_NOT_FOUND";
    public static final String PARTS_CATEGORY_NOT_FOUND = "PARTS_CATEGORY_NOT_FOUND";
    public static final String PARTS_CATEGORY_INVALID = "PARTS_CATEGORY_INVALID";
    public static final String PARTS_CATEGORY_DUPLICATE = "PARTS_CATEGORY_DUPLICATE";
    public static final String PARTS_CONDITION_NOT_ALLOWED = "PARTS_CONDITION_NOT_ALLOWED";
    public static final String PARTS_OFFER_NOT_FOUND = "PARTS_OFFER_NOT_FOUND";
    public static final String PARTS_OFFER_INVALID = "PARTS_OFFER_INVALID";
    public static final String PARTS_OFFER_STATE = "PARTS_OFFER_STATE";
    public static final String PARTS_OFFER_UNAVAILABLE = "PARTS_OFFER_UNAVAILABLE";
    public static final String PARTS_OUT_OF_STOCK = "PARTS_OUT_OF_STOCK";
    public static final String PARTS_BRAND_NOT_FOUND = "PARTS_BRAND_NOT_FOUND";
    public static final String PARTS_BRAND_DUPLICATE = "PARTS_BRAND_DUPLICATE";
    public static final String PARTS_LOGO_INVALID = "PARTS_LOGO_INVALID";
    public static final String PARTS_LOGO_TOO_LARGE = "PARTS_LOGO_TOO_LARGE";
    public static final String PARTS_PHOTO_INVALID = "PARTS_PHOTO_INVALID";
    public static final String PARTS_SIZE_INVALID = "PARTS_SIZE_INVALID";
    public static final String PARTS_COMPAT_INVALID = "PARTS_COMPAT_INVALID";
    public static final String PARTS_ORDER_NOT_FOUND = "PARTS_ORDER_NOT_FOUND";
    public static final String PARTS_ORDER_INVALID = "PARTS_ORDER_INVALID";
    public static final String PARTS_ORDER_STATE = "PARTS_ORDER_STATE";
    public static final String PARTS_ORDER_MIXED_STORES = "PARTS_ORDER_MIXED_STORES";
    public static final String PARTS_PAY_IN_STORE_DISABLED = "PARTS_PAY_IN_STORE_DISABLED";
    public static final String PARTS_PAYMENT_UNAVAILABLE = "PARTS_PAYMENT_UNAVAILABLE";
    public static final String PARTS_WORKSHOP_NOT_FOUND = "PARTS_WORKSHOP_NOT_FOUND";
    public static final String PARTS_CSV_INVALID = "PARTS_CSV_INVALID";
    public static final String PARTS_SETTLEMENT_NOT_FOUND = "PARTS_SETTLEMENT_NOT_FOUND";
    public static final String PARTS_SETTLEMENT_PERIOD_INVALID = "PARTS_SETTLEMENT_PERIOD_INVALID";
    public static final String PARTS_SETTLEMENT_PAID = "PARTS_SETTLEMENT_PAID";
    /** Too many orders to pay at the store still open (for the buyer, or at this store). */
    public static final String PARTS_IN_STORE_LIMIT = "PARTS_IN_STORE_LIMIT";
    /** add-accesorios-compatibles: the vehicle (garage car of another person, unpublished listing) is not found. */
    public static final String PARTS_VEHICLE_NOT_FOUND = "PARTS_VEHICLE_NOT_FOUND";
    public static final String PARTS_VEHICLE_INVALID = "PARTS_VEHICLE_INVALID";
    public static final String PARTS_WHEEL_SPEC_NOT_FOUND = "PARTS_WHEEL_SPEC_NOT_FOUND";
    public static final String PARTS_WHEEL_SPEC_INVALID = "PARTS_WHEEL_SPEC_INVALID";
    public static final String PARTS_KIT_NOT_FOUND = "PARTS_KIT_NOT_FOUND";
    public static final String PARTS_KIT_INVALID = "PARTS_KIT_INVALID";
    /** An item of the kit is paused, out of stock or its store is not active: the discount does not apply. */
    public static final String PARTS_KIT_UNAVAILABLE = "PARTS_KIT_UNAVAILABLE";
    /** The kit discount is money Motoria gives up: only ADMIN changes it. */
    public static final String PARTS_KIT_DISCOUNT_ADMIN_ONLY = "PARTS_KIT_DISCOUNT_ADMIN_ONLY";

    private PartsErrorCodes() {
    }
}
