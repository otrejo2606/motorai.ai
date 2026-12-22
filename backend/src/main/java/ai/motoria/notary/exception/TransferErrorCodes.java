package ai.motoria.notary.exception;

/**
 * Error codes of the notarial transfer (add-citas-y-compraventa). The portals translate them under errors.CODE.
 */
public final class TransferErrorCodes {

    public static final String TRANSFER_NOT_FOUND = "TRANSFER_NOT_FOUND";
    public static final String TRANSFER_INVALID_TRANSITION = "TRANSFER_INVALID_TRANSITION";
    public static final String TRANSFER_NOT_OFFERED = "TRANSFER_NOT_OFFERED";
    public static final String TRANSFER_APPOINTMENT_REQUIRED = "TRANSFER_APPOINTMENT_REQUIRED";
    public static final String TRANSFER_ALREADY_REQUESTED = "TRANSFER_ALREADY_REQUESTED";
    public static final String TRANSFER_NOTARY_NOT_ASSIGNABLE = "TRANSFER_NOTARY_NOT_ASSIGNABLE";
    public static final String TRANSFER_CONSENT_PENDING = "TRANSFER_CONSENT_PENDING";
    public static final String TRANSFER_CONSENT_VERSION_OUTDATED = "TRANSFER_CONSENT_VERSION_OUTDATED";
    public static final String TRANSFER_SCHEDULE_REQUIRED = "TRANSFER_SCHEDULE_REQUIRED";
    public static final String TRANSFER_SCHEDULE_IN_PAST = "TRANSFER_SCHEDULE_IN_PAST";
    public static final String TRANSFER_REASON_REQUIRED = "TRANSFER_REASON_REQUIRED";

    // add-modulo-notarios
    public static final String TRANSFER_FEES_ALREADY_PAID = "TRANSFER_FEES_ALREADY_PAID";
    public static final String TRANSFER_FEES_PENDING = "TRANSFER_FEES_PENDING";
    public static final String TRANSFER_TERMS_INVALID = "TRANSFER_TERMS_INVALID";
    public static final String TRANSFER_DEED_DATA_REQUIRED = "TRANSFER_DEED_DATA_REQUIRED";
    public static final String TRANSFER_REGISTRY_DATA_REQUIRED = "TRANSFER_REGISTRY_DATA_REQUIRED";
    public static final String CASE_DRAFT_NOT_FOUND = "CASE_DRAFT_NOT_FOUND";
    public static final String CASE_DRAFT_INVALID = "CASE_DRAFT_INVALID";
    public static final String CASE_DRAFT_NOT_IN_REVIEW = "CASE_DRAFT_NOT_IN_REVIEW";
    public static final String CASE_ALREADY_ACCEPTED = "CASE_ALREADY_ACCEPTED";
    public static final String CASE_OTP_CHANNEL_UNAVAILABLE = "CASE_OTP_CHANNEL_UNAVAILABLE";
    public static final String CASE_OTP_RESEND_LIMIT = "CASE_OTP_RESEND_LIMIT";
    public static final String CASE_OTP_RESEND_TOO_SOON = "CASE_OTP_RESEND_TOO_SOON";
    public static final String CASE_OTP_INVALID = "CASE_OTP_INVALID";
    public static final String CASE_OTP_EXPIRED = "CASE_OTP_EXPIRED";
    public static final String CASE_OTP_LOCKED = "CASE_OTP_LOCKED";
    public static final String CASE_OTP_NOT_REQUESTED = "CASE_OTP_NOT_REQUESTED";
    public static final String CASE_DOCUMENT_INVALID = "CASE_DOCUMENT_INVALID";
    public static final String CASE_DOCUMENT_NOT_FOUND = "CASE_DOCUMENT_NOT_FOUND";
    public static final String CASE_TEMPLATE_NOT_FOUND = "CASE_TEMPLATE_NOT_FOUND";
    public static final String CASE_TEMPLATE_INVALID = "CASE_TEMPLATE_INVALID";
    public static final String CASE_CHECK_INVALID = "CASE_CHECK_INVALID";
    public static final String CASE_PAYMENT_UNAVAILABLE = "CASE_PAYMENT_UNAVAILABLE";
    public static final String CASE_NOT_PAYER = "CASE_NOT_PAYER";
    public static final String CASE_DIGITAL_SIGNATURE_DISABLED = "CASE_DIGITAL_SIGNATURE_DISABLED";
    /** The notary is suspended or has a lapsed credential: their files stay frozen until reinstated or reassigned. */
    public static final String NOTARY_NOT_IN_GOOD_STANDING = "NOTARY_NOT_IN_GOOD_STANDING";
    public static final String CASE_CHANGE_REQUEST_NOT_FOUND = "CASE_CHANGE_REQUEST_NOT_FOUND";
    /** The version or the fingerprint of the draft the party saw is no longer the one under review. */
    public static final String CASE_DRAFT_OUTDATED = "CASE_DRAFT_OUTDATED";
    /** The terms cannot change while a share of the expenses is being paid or is paid. */
    public static final String CASE_FEES_CHARGE_OPEN = "CASE_FEES_CHARGE_OPEN";
    /** The fees agreed outside the range of the tariff wait for the backoffice. */
    public static final String CASE_FEES_UNDER_REVIEW = "CASE_FEES_UNDER_REVIEW";
    public static final String CASE_FEES_NOT_HELD = "CASE_FEES_NOT_HELD";

    private TransferErrorCodes() {
    }
}
