package ai.motoria.financing.exception;

/** Error codes of the financing module (add-estudio-crediticio). The portals translate them. */
public final class FinancingErrorCodes {

    public static final String BANK_NOT_FOUND = "BANK_NOT_FOUND";
    public static final String BANK_NAME_TAKEN = "BANK_NAME_TAKEN";
    public static final String BANK_OPERATOR_UNKNOWN_USER = "BANK_OPERATOR_UNKNOWN_USER";
    public static final String BANK_OPERATOR_OTHER_BANK = "BANK_OPERATOR_OTHER_BANK";
    public static final String NOT_BANK_OPERATOR = "NOT_BANK_OPERATOR";
    /** The bank of the operator was deactivated: its operators lose access to the bank portal (HTTP 403). */
    public static final String BANK_INACTIVE = "BANK_INACTIVE";
    public static final String LOAN_PRODUCT_NOT_FOUND = "LOAN_PRODUCT_NOT_FOUND";
    public static final String LOAN_PRODUCT_INVALID = "LOAN_PRODUCT_INVALID";
    public static final String CREDIT_LISTING_NOT_AVAILABLE = "CREDIT_LISTING_NOT_AVAILABLE";
    public static final String CREDIT_OWN_LISTING = "CREDIT_OWN_LISTING";
    /** «Precio a consultar»: the listing price is not public, the buyer must type the agreed price (HTTP 400). */
    public static final String CREDIT_PRICE_REQUIRED = "CREDIT_PRICE_REQUIRED";
    public static final String CREDIT_DOWN_PAYMENT_INVALID = "CREDIT_DOWN_PAYMENT_INVALID";
    public static final String CREDIT_PROFILE_REQUIRED = "CREDIT_PROFILE_REQUIRED";
    public static final String CREDIT_IDENTITY_REQUIRED = "CREDIT_IDENTITY_REQUIRED";
    public static final String CREDIT_CONSENT_REQUIRED = "CREDIT_CONSENT_REQUIRED";
    public static final String CREDIT_PRODUCT_NOT_AVAILABLE = "CREDIT_PRODUCT_NOT_AVAILABLE";
    public static final String CREDIT_TERMS_NOT_MET = "CREDIT_TERMS_NOT_MET";
    public static final String CREDIT_APPLICATION_DUPLICATE = "CREDIT_APPLICATION_DUPLICATE";
    public static final String CREDIT_APPLICATION_LIMIT = "CREDIT_APPLICATION_LIMIT";
    public static final String CREDIT_APPLICATION_NOT_FOUND = "CREDIT_APPLICATION_NOT_FOUND";
    public static final String CREDIT_APPLICATION_CLOSED = "CREDIT_APPLICATION_CLOSED";
    public static final String CREDIT_DECISION_INVALID = "CREDIT_DECISION_INVALID";
    public static final String CREDIT_LEAD_INVALID_STATE = "CREDIT_LEAD_INVALID_STATE";
    public static final String CREDIT_PRIOR_CONTACT_LATE = "CREDIT_PRIOR_CONTACT_LATE";
    public static final String CREDIT_FORMALIZATION_INVALID = "CREDIT_FORMALIZATION_INVALID";
    public static final String BANK_AGREEMENT_NOT_FOUND = "BANK_AGREEMENT_NOT_FOUND";
    public static final String BANK_AGREEMENT_INVALID = "BANK_AGREEMENT_INVALID";
    public static final String TRANSFER_TARIFF_INVALID = "TRANSFER_TARIFF_INVALID";
    public static final String SETTLEMENT_NOT_FOUND = "SETTLEMENT_NOT_FOUND";
    public static final String SETTLEMENT_ALREADY_RECONCILED = "SETTLEMENT_ALREADY_RECONCILED";
    public static final String SETTLEMENT_PERIOD_INVALID = "SETTLEMENT_PERIOD_INVALID";

    private FinancingErrorCodes() {
    }
}
