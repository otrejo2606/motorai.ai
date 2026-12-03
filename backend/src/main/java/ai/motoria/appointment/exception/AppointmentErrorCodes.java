package ai.motoria.appointment.exception;

/**
 * Stable error codes of the appointment module (add-citas-y-compraventa, design D3). The frontend translates them with
 * errors.CODE. Messages never contain personal data.
 */
public final class AppointmentErrorCodes {

    /** HTTP 404: the appointment does not exist or the caller is not one of its parties. */
    public static final String APPOINTMENT_NOT_FOUND = "APPOINTMENT_NOT_FOUND";
    /** HTTP 409: the status does not allow this action (see AppointmentStatus#canMoveTo). */
    public static final String APPOINTMENT_INVALID_TRANSITION = "APPOINTMENT_INVALID_TRANSITION";
    /** HTTP 409: another appointment holds the slot; details carry other free slots (ISO instants) when known. */
    public static final String APPOINTMENT_SLOT_TAKEN = "APPOINTMENT_SLOT_TAKEN";
    /** HTTP 422: the slot is outside the seller availability, the safe point hours or the booking window. */
    public static final String APPOINTMENT_SLOT_UNAVAILABLE = "APPOINTMENT_SLOT_UNAVAILABLE";
    /** HTTP 422: the listing does not exist or is not published. */
    public static final String APPOINTMENT_LISTING_NOT_AVAILABLE = "APPOINTMENT_LISTING_NOT_AVAILABLE";
    /** HTTP 422: the seller cannot book a visit to their own vehicle. */
    public static final String APPOINTMENT_OWN_LISTING = "APPOINTMENT_OWN_LISTING";
    /** HTTP 409: the buyer already has an active appointment for this listing. */
    public static final String APPOINTMENT_ALREADY_ACTIVE = "APPOINTMENT_ALREADY_ACTIVE";
    /** HTTP 403: only the seller who owns the listing manages its availability. */
    public static final String APPOINTMENT_ACCESS_DENIED = "APPOINTMENT_ACCESS_DENIED";
    /** HTTP 422: the visit cannot be marked completed or no-show before it starts. */
    public static final String APPOINTMENT_NOT_STARTED = "APPOINTMENT_NOT_STARTED";
    /** HTTP 400: Motoria must give the reason when it cancels. */
    public static final String APPOINTMENT_REASON_REQUIRED = "APPOINTMENT_REASON_REQUIRED";

    // Safe points
    public static final String APPOINTMENT_SAFE_POINT_NOT_FOUND = "APPOINTMENT_SAFE_POINT_NOT_FOUND";
    public static final String APPOINTMENT_SAFE_POINT_INACTIVE = "APPOINTMENT_SAFE_POINT_INACTIVE";
    public static final String APPOINTMENT_SAFE_POINT_NAME_TAKEN = "APPOINTMENT_SAFE_POINT_NAME_TAKEN";
    /** HTTP 400; details carry APPOINTMENT_WINDOW_* codes. */
    public static final String APPOINTMENT_SAFE_POINT_INVALID = "APPOINTMENT_SAFE_POINT_INVALID";

    // Seller availability (HTTP 400 APPOINTMENT_AVAILABILITY_INVALID with these codes in details)
    public static final String APPOINTMENT_AVAILABILITY_INVALID = "APPOINTMENT_AVAILABILITY_INVALID";
    public static final String APPOINTMENT_WINDOW_RANGE_INVALID = "APPOINTMENT_WINDOW_RANGE_INVALID";
    public static final String APPOINTMENT_WINDOW_OVERLAP = "APPOINTMENT_WINDOW_OVERLAP";
    public static final String APPOINTMENT_TOO_MANY_WINDOWS = "APPOINTMENT_TOO_MANY_WINDOWS";
    public static final String APPOINTMENT_BLOCKED_DATE_INVALID = "APPOINTMENT_BLOCKED_DATE_INVALID";

    private AppointmentErrorCodes() {
    }
}
