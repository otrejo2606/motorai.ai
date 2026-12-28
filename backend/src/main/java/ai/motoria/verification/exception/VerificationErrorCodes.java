package ai.motoria.verification.exception;

/**
 * Error codes of the verification orders (add-orden-verificacion). The portals translate them.
 */
public final class VerificationErrorCodes {

    public static final String VERIFICATION_NOT_AVAILABLE = "VERIFICATION_NOT_AVAILABLE";
    public static final String VERIFICATION_PRICE_MISMATCH = "VERIFICATION_PRICE_MISMATCH";
    public static final String VERIFICATION_INVALID_PLATE = "VERIFICATION_INVALID_PLATE";
    public static final String VERIFICATION_INVALID_LINK = "VERIFICATION_INVALID_LINK";
    public static final String VERIFICATION_OWNER_CONSENT_REQUIRED = "VERIFICATION_OWNER_CONSENT_REQUIRED";
    public static final String VERIFICATION_CONTACT_REQUIRED = "VERIFICATION_CONTACT_REQUIRED";
    public static final String VERIFICATION_ORDER_NOT_FOUND = "VERIFICATION_ORDER_NOT_FOUND";
    public static final String VERIFICATION_INVALID_STATE = "VERIFICATION_INVALID_STATE";
    public static final String VERIFICATION_NOT_DELIVERABLE = "VERIFICATION_NOT_DELIVERABLE";
    public static final String VERIFICATION_PARTNER_NOT_FOUND = "VERIFICATION_PARTNER_NOT_FOUND";
    public static final String VERIFICATION_REGISTRY_UNAVAILABLE = "VERIFICATION_REGISTRY_UNAVAILABLE";
    public static final String VERIFICATION_REPORT_NOT_FOUND = "VERIFICATION_REPORT_NOT_FOUND";
    public static final String VERIFICATION_TOO_MANY_OPEN = "VERIFICATION_TOO_MANY_OPEN";

    private VerificationErrorCodes() {
    }
}
