package ai.motoria.common.exception;

import java.util.List;

/**
 * The request is syntactically valid but a value is not acceptable (HTTP 400), for example
 * {@code VEHICLE_PLATE_INVALID}. {@code details} may carry the offending values (for example unknown codes).
 */
public class InvalidRequestException extends MotoriaException {

    public InvalidRequestException(String code, String message) {
        super(400, code, message);
    }

    public InvalidRequestException(String code, String message, List<String> details) {
        super(400, code, message, details);
    }
}
