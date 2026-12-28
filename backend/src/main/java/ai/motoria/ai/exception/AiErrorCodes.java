package ai.motoria.ai.exception;

/**
 * Stable error codes of the ai module.
 */
public final class AiErrorCodes {

    public static final String AI_NOT_CONFIGURED = "AI_NOT_CONFIGURED";
    public static final String AI_PROVIDER_ERROR = "AI_PROVIDER_ERROR";
    public static final String AI_UNAVAILABLE = "AI_UNAVAILABLE";
    public static final String AI_OUTPUT_INVALID = "AI_OUTPUT_INVALID";
    public static final String AI_DOCUMENT_UNAVAILABLE = "AI_DOCUMENT_UNAVAILABLE";
    public static final String AI_DOCUMENT_UNREADABLE = "AI_DOCUMENT_UNREADABLE";

    // add-comparador-precio (design D10).
    public static final String PRICING_LISTING_NOT_FOUND = "PRICING_LISTING_NOT_FOUND";
    public static final String COMPARE_SIZE_INVALID = "COMPARE_SIZE_INVALID";
    public static final String RECOMMENDATION_CRITERIA_INVALID = "RECOMMENDATION_CRITERIA_INVALID";
    public static final String REFERENCE_PRICE_INVALID = "REFERENCE_PRICE_INVALID";
    public static final String REFERENCE_PRICE_NOT_FOUND = "REFERENCE_PRICE_NOT_FOUND";
    /** Bulk load of reference prices with at least one invalid row; details are {@code "row N: problem"}. */
    public static final String REFERENCE_PRICE_IMPORT_INVALID = "REFERENCE_PRICE_IMPORT_INVALID";
    public static final String RUNNING_COST_INVALID = "RUNNING_COST_INVALID";
    public static final String RUNNING_COST_NOT_FOUND = "RUNNING_COST_NOT_FOUND";
    /** Line of the reference maintenance plan not valid; details name the problems (scope, yearRange, interval...). */
    public static final String MAINTENANCE_PLAN_INVALID = "MAINTENANCE_PLAN_INVALID";
    public static final String MAINTENANCE_PLAN_NOT_FOUND = "MAINTENANCE_PLAN_NOT_FOUND";
    public static final String AI_INFERENCE_NOT_FOUND = "AI_INFERENCE_NOT_FOUND";
    public static final String PRICING_USE_CASE_INVALID = "PRICING_USE_CASE_INVALID";

    private AiErrorCodes() {
    }
}
