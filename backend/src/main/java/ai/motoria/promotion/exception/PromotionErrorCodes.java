package ai.motoria.promotion.exception;

/**
 * Error codes of the promotion module (add-promocion-redes). The portals translate them.
 */
public final class PromotionErrorCodes {

    public static final String PROMOTION_NOT_AVAILABLE = "PROMOTION_NOT_AVAILABLE";
    public static final String PROMOTION_FEE_MISMATCH = "PROMOTION_FEE_MISMATCH";
    public static final String PROMOTION_LISTING_NOT_PUBLISHED = "PROMOTION_LISTING_NOT_PUBLISHED";
    public static final String PROMOTION_ALREADY_PENDING = "PROMOTION_ALREADY_PENDING";
    public static final String PROMOTION_NOT_FOUND = "PROMOTION_NOT_FOUND";
    public static final String LISTING_NOT_FOUND = "LISTING_NOT_FOUND";
    public static final String NOT_LISTING_OWNER = "NOT_LISTING_OWNER";
    public static final String SOCIAL_POST_NOT_FOUND = "SOCIAL_POST_NOT_FOUND";
    public static final String SOCIAL_POST_INVALID_STATE = "SOCIAL_POST_INVALID_STATE";
    public static final String SOCIAL_POST_LISTING_NOT_PUBLISHED = "SOCIAL_POST_LISTING_NOT_PUBLISHED";
    public static final String SOCIAL_PUBLISHER_MANUAL = "SOCIAL_PUBLISHER_MANUAL";
    public static final String SOCIAL_POST_INVALID_URL = "SOCIAL_POST_INVALID_URL";

    // add-captacion-mercado D7/D8/D9
    public static final String PROMOTION_CREDIT_NOT_AVAILABLE = "PROMOTION_CREDIT_NOT_AVAILABLE";
    public static final String ROUNDUP_NOT_ENOUGH_LISTINGS = "ROUNDUP_NOT_ENOUGH_LISTINGS";

    // add-videos-redes
    public static final String SOCIAL_VIDEO_NOT_FOUND = "SOCIAL_VIDEO_NOT_FOUND";
    public static final String SOCIAL_VIDEO_INVALID_STATE = "SOCIAL_VIDEO_INVALID_STATE";
    public static final String SOCIAL_VIDEO_MISSING_RECORDINGS = "SOCIAL_VIDEO_MISSING_RECORDINGS";
    public static final String SOCIAL_VIDEO_LISTING_REQUIRED = "SOCIAL_VIDEO_LISTING_REQUIRED";
    public static final String SOCIAL_VIDEO_LISTING_WITHOUT_PHOTO = "SOCIAL_VIDEO_LISTING_WITHOUT_PHOTO";
    public static final String SOCIAL_VIDEO_INVALID_AUDIO = "SOCIAL_VIDEO_INVALID_AUDIO";
    public static final String SOCIAL_VIDEO_INVALID_FILE = "SOCIAL_VIDEO_INVALID_FILE";
    public static final String SOCIAL_VIDEO_WORKER_UNAUTHORIZED = "SOCIAL_VIDEO_WORKER_UNAUTHORIZED";

    private PromotionErrorCodes() {
    }
}
