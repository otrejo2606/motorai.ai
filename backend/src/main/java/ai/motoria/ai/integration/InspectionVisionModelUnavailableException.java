package ai.motoria.ai.integration;

/**
 * The inspection vision model is not configured, did not answer in time or answered something unusable. The
 * inspection is never blocked: it goes to the analyst with the alert AI_ANALYSIS_FAILED and this code
 * (one of {@code AiErrorCodes}).
 */
public class InspectionVisionModelUnavailableException extends RuntimeException {

    private final String code;

    public InspectionVisionModelUnavailableException(String code, String message) {
        super(message);
        this.code = code;
    }

    public InspectionVisionModelUnavailableException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
