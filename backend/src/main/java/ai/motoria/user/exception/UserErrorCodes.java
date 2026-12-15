package ai.motoria.user.exception;

/**
 * Stable error codes of the user module (the frontend translates them).
 */
public final class UserErrorCodes {

    public static final String PROFILE_NOT_FOUND = "PROFILE_NOT_FOUND";
    public static final String PROFILE_CONCURRENT_CREATION = "PROFILE_CONCURRENT_CREATION";
    public static final String PROFILE_INCOMPLETE = "PROFILE_INCOMPLETE";
    public static final String PROFILE_ID_NUMBER_INVALID = "PROFILE_ID_NUMBER_INVALID";
    public static final String PROFILE_ID_NUMBER_LOCKED = "PROFILE_ID_NUMBER_LOCKED";
    public static final String PROFILE_ID_TYPE_REQUIRED = "PROFILE_ID_TYPE_REQUIRED";
    public static final String USER_CRYPTO_KEY_MISSING = "USER_CRYPTO_KEY_MISSING";
    public static final String USER_CRYPTO_FAILED = "USER_CRYPTO_FAILED";
    public static final String IDENTITY_ALREADY_VERIFIED = "IDENTITY_ALREADY_VERIFIED";
    public static final String IDENTITY_VERIFICATION_PENDING = "IDENTITY_VERIFICATION_PENDING";
    public static final String IDENTITY_VERIFICATION_NOT_FOUND = "IDENTITY_VERIFICATION_NOT_FOUND";
    public static final String IDENTITY_VERIFICATION_INVALID_STATE = "IDENTITY_VERIFICATION_INVALID_STATE";
    public static final String IDENTITY_CHALLENGE_EXPIRED = "IDENTITY_CHALLENGE_EXPIRED";
    public static final String IDENTITY_MEDIA_INVALID = "IDENTITY_MEDIA_INVALID";
    public static final String IDENTITY_MANUAL_QUOTA_EXHAUSTED = "IDENTITY_MANUAL_QUOTA_EXHAUSTED";
    public static final String IDENTITY_SELF_REVIEW_FORBIDDEN = "IDENTITY_SELF_REVIEW_FORBIDDEN";
    public static final String PERSON_REGISTRY_UNAVAILABLE = "PERSON_REGISTRY_UNAVAILABLE";
    public static final String PERSON_REGISTRY_NOT_CONFIGURED = "PERSON_REGISTRY_NOT_CONFIGURED";
    public static final String PERSON_REGISTRY_QUOTA_EXHAUSTED = "PERSON_REGISTRY_QUOTA_EXHAUSTED";
    public static final String PERSON_REGISTRY_ID_TYPE_UNSUPPORTED = "PERSON_REGISTRY_ID_TYPE_UNSUPPORTED";
    public static final String PERSON_REGISTRY_ID_NUMBER_INVALID = "PERSON_REGISTRY_ID_NUMBER_INVALID";

    // add-captacion-mercado D7
    public static final String REFERRAL_CODE_INVALID = "REFERRAL_CODE_INVALID";
    public static final String REFERRAL_ALREADY_SET = "REFERRAL_ALREADY_SET";
    public static final String REFERRAL_TOO_LATE = "REFERRAL_TOO_LATE";
    public static final String REFERRAL_SELF = "REFERRAL_SELF";

    private UserErrorCodes() {
    }
}
