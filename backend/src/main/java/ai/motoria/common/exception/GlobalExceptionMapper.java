package ai.motoria.common.exception;

import io.quarkus.logging.Log;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.time.Instant;
import java.util.List;

@Provider
public class GlobalExceptionMapper implements ExceptionMapper<Exception> {

    @Override
    public Response toResponse(Exception exception) {
        if (exception instanceof MotoriaException motoriaException) {
            return Response.status(motoriaException.getStatus())
                    .entity(new ErrorResponse(
                            motoriaException.getCode(),
                            motoriaException.getMessage(),
                            Instant.now(),
                            motoriaException.getDetails()))
                    .type(MediaType.APPLICATION_JSON_TYPE)
                    .build();
        }
        if (exception instanceof ConstraintViolationException constraintViolationException) {
            return buildValidationError(constraintViolationException);
        }
        if (exception instanceof WebApplicationException webApplicationException) {
            return buildHttpError(webApplicationException);
        }
        Log.error("Unhandled exception", exception);
        return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                .entity(new ErrorResponse("INTERNAL_ERROR", "An unexpected error occurred.", Instant.now()))
                .type(MediaType.APPLICATION_JSON_TYPE)
                .build();
    }

    /**
     * Keeps the status of the framework's own HTTP errors (404 unknown route, 405, 406, 415 media type) instead of
     * turning them into a 500; the body is the stable error shape, without the framework's message.
     */
    private Response buildHttpError(WebApplicationException exception) {
        int status = exception.getResponse() == null ? 500 : exception.getResponse().getStatus();
        if (status >= 500) {
            Log.error("Unhandled HTTP exception", exception);
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(new ErrorResponse("INTERNAL_ERROR", "An unexpected error occurred.", Instant.now()))
                    .type(MediaType.APPLICATION_JSON_TYPE)
                    .build();
        }
        Response.Status known = Response.Status.fromStatusCode(status);
        String code = known == null ? "HTTP_" + status : known.name();
        String message = known == null ? "The request could not be processed." : known.getReasonPhrase() + ".";
        return Response.status(status)
                .entity(new ErrorResponse(code, message, Instant.now()))
                .type(MediaType.APPLICATION_JSON_TYPE)
                .build();
    }

    private Response buildValidationError(ConstraintViolationException exception) {
        List<ValidationErrorDetail> violations = exception.getConstraintViolations().stream()
                .map(violation -> new ValidationErrorDetail(extractLeafField(violation.getPropertyPath().toString()), violation.getMessage()))
                .toList();

        return Response.status(Response.Status.BAD_REQUEST)
                .entity(new ValidationErrorResponse(
                        "VALIDATION_ERROR",
                        "Request validation failed.",
                        Instant.now(),
                        violations))
                .type(MediaType.APPLICATION_JSON_TYPE)
                .build();
    }

    private String extractLeafField(String path) {
        int lastSeparator = path.lastIndexOf('.');
        return lastSeparator >= 0 ? path.substring(lastSeparator + 1) : path;
    }
}
