package ai.motoria.notary.exception;

/**
 * Stable error codes of the notary module (the frontend translates them with notary.errors.CODE). Submission and
 * approval errors carry in {@code details} the specific codes plus the names of the missing fields and the missing or
 * rejected document types. Messages never contain personal data.
 */
public final class NotaryErrorCodes {

    public static final String NOTARY_APPLICATION_NOT_FOUND = "NOTARY_APPLICATION_NOT_FOUND";
    public static final String NOTARY_INVALID_STATE = "NOTARY_INVALID_STATE";
    public static final String NOTARY_NOT_EDITABLE = "NOTARY_NOT_EDITABLE";
    public static final String NOTARY_IDENTITY_LOCKED = "NOTARY_IDENTITY_LOCKED";
    public static final String NOTARY_CONFLICT = "NOTARY_CONFLICT";
    public static final String NOTARY_SELF_REVIEW_FORBIDDEN = "NOTARY_SELF_REVIEW_FORBIDDEN";

    // Formats and coherence (on every save)
    public static final String NOTARY_DATA_INVALID = "NOTARY_DATA_INVALID";
    public static final String NOTARY_ID_TYPE_REQUIRED = "NOTARY_ID_TYPE_REQUIRED";
    public static final String NOTARY_ID_NUMBER_INVALID = "NOTARY_ID_NUMBER_INVALID";
    public static final String NOTARY_PHONE_INVALID = "NOTARY_PHONE_INVALID";
    public static final String NOTARY_BAR_CARD_INVALID = "NOTARY_BAR_CARD_INVALID";
    public static final String NOTARY_BAR_ADMISSION_DATE_INVALID = "NOTARY_BAR_ADMISSION_DATE_INVALID";
    public static final String NOTARY_BAR_STANDING_DATES_INVALID = "NOTARY_BAR_STANDING_DATES_INVALID";
    public static final String NOTARY_DNN_CODE_INVALID = "NOTARY_DNN_CODE_INVALID";
    public static final String NOTARY_DNN_DATES_INVALID = "NOTARY_DNN_DATES_INVALID";
    public static final String NOTARY_DIGITAL_DEED_REQUIRES_SIGNATURE = "NOTARY_DIGITAL_DEED_REQUIRES_SIGNATURE";
    public static final String NOTARY_OFFICE_HOURS_INVALID = "NOTARY_OFFICE_HOURS_INVALID";
    public static final String NOTARY_POLICY_AMOUNT_INVALID = "NOTARY_POLICY_AMOUNT_INVALID";
    public static final String NOTARY_POLICY_NUMBER_INVALID = "NOTARY_POLICY_NUMBER_INVALID";
    public static final String NOTARY_POLICY_DATES_INVALID = "NOTARY_POLICY_DATES_INVALID";

    // Uniqueness among applications in progress or approved (design D4)
    public static final String NOTARY_BAR_CARD_TAKEN = "NOTARY_BAR_CARD_TAKEN";
    public static final String NOTARY_DNN_CODE_TAKEN = "NOTARY_DNN_CODE_TAKEN";

    // Submission
    public static final String NOTARY_SUBMISSION_INVALID = "NOTARY_SUBMISSION_INVALID";
    public static final String NOTARY_FIELDS_MISSING = "NOTARY_FIELDS_MISSING";
    public static final String NOTARY_DECLARATION_REQUIRED = "NOTARY_DECLARATION_REQUIRED";
    public static final String NOTARY_CONSENT_REQUIRED = "NOTARY_CONSENT_REQUIRED";
    /** Approval or reinstatement while the notary has withdrawn a consent (design D13). */
    public static final String NOTARY_CONSENT_WITHDRAWN = "NOTARY_CONSENT_WITHDRAWN";
    public static final String NOTARY_BAR_STANDING_EXPIRED = "NOTARY_BAR_STANDING_EXPIRED";
    public static final String NOTARY_DNN_EXPIRED = "NOTARY_DNN_EXPIRED";
    public static final String NOTARY_SIGNATURE_EXPIRED = "NOTARY_SIGNATURE_EXPIRED";
    public static final String NOTARY_POLICY_EXPIRED = "NOTARY_POLICY_EXPIRED";
    public static final String NOTARY_POLICY_NOT_IN_FORCE = "NOTARY_POLICY_NOT_IN_FORCE";
    public static final String NOTARY_DOCUMENTS_MISSING = "NOTARY_DOCUMENTS_MISSING";
    public static final String NOTARY_DOCUMENT_REJECTED = "NOTARY_DOCUMENT_REJECTED";

    // Documents
    public static final String NOTARY_DOCUMENT_INVALID = "NOTARY_DOCUMENT_INVALID";
    public static final String NOTARY_DOCUMENT_NOT_FOUND = "NOTARY_DOCUMENT_NOT_FOUND";
    public static final String NOTARY_DOCUMENT_REASON_REQUIRED = "NOTARY_DOCUMENT_REASON_REQUIRED";

    // Review
    public static final String NOTARY_CREDENTIAL_NOT_APPLICABLE = "NOTARY_CREDENTIAL_NOT_APPLICABLE";
    public static final String NOTARY_APPROVAL_INCOMPLETE = "NOTARY_APPROVAL_INCOMPLETE";
    public static final String NOTARY_CREDENTIAL_UNVERIFIED = "NOTARY_CREDENTIAL_UNVERIFIED";
    public static final String NOTARY_DOCUMENT_NOT_ACCEPTED = "NOTARY_DOCUMENT_NOT_ACCEPTED";
    public static final String NOTARY_CREDENTIAL_LAPSED = "NOTARY_CREDENTIAL_LAPSED";
    public static final String NOTARY_REASON_REQUIRED = "NOTARY_REASON_REQUIRED";

    private NotaryErrorCodes() {
    }
}
