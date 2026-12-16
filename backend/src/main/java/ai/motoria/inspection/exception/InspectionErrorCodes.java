package ai.motoria.inspection.exception;

/**
 * Stable error codes of the inspection module (the frontend translates them).
 */
public final class InspectionErrorCodes {

    public static final String INSPECTION_NOT_FOUND = "INSPECTION_NOT_FOUND";
    public static final String INSPECTION_ACCESS_DENIED = "INSPECTION_ACCESS_DENIED";
    public static final String INSPECTION_INVALID_STATE = "INSPECTION_INVALID_STATE";
    public static final String INSPECTION_ALREADY_ACTIVE = "INSPECTION_ALREADY_ACTIVE";
    public static final String INSPECTION_LISTING_NOT_FOUND = "INSPECTION_LISTING_NOT_FOUND";
    public static final String INSPECTION_LISTING_NOT_ACTIVE = "INSPECTION_LISTING_NOT_ACTIVE";
    public static final String INSPECTION_VEHICLE_NOT_VERIFIED = "INSPECTION_VEHICLE_NOT_VERIFIED";
    /** add-motos-cuadraciclos: the AI inspection protocol and checklist are for cars only. */
    public static final String INSPECTION_CATEGORY_NOT_SUPPORTED = "INSPECTION_CATEGORY_NOT_SUPPORTED";
    public static final String INSPECTION_PHOTOS_INCOMPLETE = "INSPECTION_PHOTOS_INCOMPLETE";
    public static final String INSPECTION_FEE_MISMATCH = "INSPECTION_FEE_MISMATCH";
    public static final String INSPECTION_MODE_INVALID = "INSPECTION_MODE_INVALID";
    public static final String INSPECTION_OPERATOR_NOT_ALLOWED = "INSPECTION_OPERATOR_NOT_ALLOWED";
    public static final String INSPECTION_PHOTO_INVALID = "INSPECTION_PHOTO_INVALID";
    public static final String INSPECTION_PHOTO_SLOT_UNKNOWN = "INSPECTION_PHOTO_SLOT_UNKNOWN";
    public static final String INSPECTION_PHOTO_CONFLICT = "INSPECTION_PHOTO_CONFLICT";
    public static final String INSPECTION_CAPTURE_INCOMPLETE = "INSPECTION_CAPTURE_INCOMPLETE";
    public static final String INSPECTION_CHECKLIST_NOT_OFFERED = "INSPECTION_CHECKLIST_NOT_OFFERED";
    public static final String INSPECTION_CHECKLIST_ITEM_UNKNOWN = "INSPECTION_CHECKLIST_ITEM_UNKNOWN";
    public static final String INSPECTION_CHECKLIST_INVALID = "INSPECTION_CHECKLIST_INVALID";
    public static final String INSPECTION_LEVEL_ABOVE_MAXIMUM = "INSPECTION_LEVEL_ABOVE_MAXIMUM";
    public static final String INSPECTION_BLOCKING_ALERT_OPEN = "INSPECTION_BLOCKING_ALERT_OPEN";
    public static final String INSPECTION_SELF_REVIEW_FORBIDDEN = "INSPECTION_SELF_REVIEW_FORBIDDEN";
    public static final String INSPECTION_FINDING_NOT_FOUND = "INSPECTION_FINDING_NOT_FOUND";
    public static final String INSPECTION_ALERT_NOT_FOUND = "INSPECTION_ALERT_NOT_FOUND";
    public static final String INSPECTION_ALERT_NOTE_REQUIRED = "INSPECTION_ALERT_NOTE_REQUIRED";
    public static final String INSPECTION_DECISION_INVALID = "INSPECTION_DECISION_INVALID";
    public static final String INSPECTION_REPORT_NOT_AVAILABLE = "INSPECTION_REPORT_NOT_AVAILABLE";
    public static final String INSPECTION_REPORT_FAILED = "INSPECTION_REPORT_FAILED";

    private InspectionErrorCodes() {
    }
}
