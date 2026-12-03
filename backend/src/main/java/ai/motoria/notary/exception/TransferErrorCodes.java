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

    private TransferErrorCodes() {
    }
}
