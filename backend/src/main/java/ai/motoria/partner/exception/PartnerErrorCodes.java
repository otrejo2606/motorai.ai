package ai.motoria.partner.exception;

/**
 * Stable error codes of the partner module (the frontend translates them).
 */
public final class PartnerErrorCodes {

    public static final String PARTNER_NOT_FOUND = "PARTNER_NOT_FOUND";
    public static final String PARTNER_INVALID_STATE = "PARTNER_INVALID_STATE";
    public static final String PARTNER_INVALID_DATA = "PARTNER_INVALID_DATA";
    public static final String PARTNER_APPROVAL_INCOMPLETE = "PARTNER_APPROVAL_INCOMPLETE";
    public static final String PARTNER_NOT_ACTIVE = "PARTNER_NOT_ACTIVE";
    public static final String PARTNER_SERVICE_NOT_OFFERED = "PARTNER_SERVICE_NOT_OFFERED";
    public static final String PARTNER_SLOT_UNAVAILABLE = "PARTNER_SLOT_UNAVAILABLE";
    public static final String PARTNER_SLOT_FULL = "PARTNER_SLOT_FULL";
    public static final String PARTNER_DATE_OUT_OF_RANGE = "PARTNER_DATE_OUT_OF_RANGE";
    public static final String PARTNER_APPOINTMENT_NOT_FOUND = "PARTNER_APPOINTMENT_NOT_FOUND";
    public static final String PARTNER_APPOINTMENT_CONFLICT = "PARTNER_APPOINTMENT_CONFLICT";
    public static final String PARTNER_APPOINTMENT_INVALID_STATE = "PARTNER_APPOINTMENT_INVALID_STATE";
    public static final String PARTNER_OPERATOR_NOT_ALLOWED = "PARTNER_OPERATOR_NOT_ALLOWED";
    public static final String PARTNER_OPERATOR_NOT_FOUND = "PARTNER_OPERATOR_NOT_FOUND";
    public static final String PARTNER_OPERATOR_CONFLICT = "PARTNER_OPERATOR_CONFLICT";

    private PartnerErrorCodes() {
    }
}
