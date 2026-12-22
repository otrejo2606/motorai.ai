package ai.motoria.common.exception;

import io.quarkus.logging.Log;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import org.hibernate.StaleStateException;
import org.hibernate.exception.LockAcquisitionException;

import java.time.Instant;
import java.util.List;

@Provider
public class GlobalExceptionMapper implements ExceptionMapper<Exception> {

    /** HTTP 409: nothing was saved because another request changed the same data; the client may repeat the request. */
    public static final String CONCURRENT_MODIFICATION = "CONCURRENT_MODIFICATION";
    static final String INVALID_REQUEST = "INVALID_REQUEST";
    static final String INVALID_STATE = "INVALID_STATE";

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
        if (isConcurrentModification(exception)) {
            // Two requests changed the same row (optimistic version check or a lock that could not be taken): nothing
            // was saved by this one and the client may repeat it.
            Log.warnv("Concurrent modification: {0}", exception.getClass().getSimpleName());
            return error(Response.Status.CONFLICT, CONCURRENT_MODIFICATION,
                    "The data changed while the request was processed. Try again.");
        }
        if (thrownByDomain(exception)) {
            // A rule guarded by a domain class that no service translated. The message is kept in the log only: it is
            // written for developers and may quote values.
            if (exception instanceof IllegalArgumentException) {
                Log.warn("Domain rule rejected the request", exception);
                return error(Response.Status.BAD_REQUEST, INVALID_REQUEST, "The request is not valid.");
            }
            Log.warn("Domain rule rejected the operation", exception);
            return error(Response.Status.CONFLICT, INVALID_STATE,
                    "The operation is not allowed in the current state.");
        }
        Log.error("Unhandled exception", exception);
        return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                .entity(new ErrorResponse("INTERNAL_ERROR", "An unexpected error occurred.", Instant.now()))
                .type(MediaType.APPLICATION_JSON_TYPE)
                .build();
    }

    private static Response error(Response.Status status, String code, String message) {
        return Response.status(status)
                .entity(new ErrorResponse(code, message, Instant.now()))
                .type(MediaType.APPLICATION_JSON_TYPE)
                .build();
    }

    /**
     * An optimistic or pessimistic lock failure, also when the commit reports it wrapped (RollbackException and the
     * like): the cause chain is searched, a few levels at most.
     */
    static boolean isConcurrentModification(Throwable exception) {
        Throwable current = exception;
        for (int depth = 0; current != null && depth < 8; depth++) {
            if (current instanceof OptimisticLockException || current instanceof PessimisticLockException
                    || current instanceof LockTimeoutException || current instanceof StaleStateException
                    || current instanceof LockAcquisitionException
                    || current instanceof org.hibernate.PessimisticLockException) {
                return true;
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        return false;
    }

    /**
     * IllegalArgumentException or IllegalStateException thrown directly by a domain class of Motoria
     * ({@code ai.motoria.<module>.domain}). The same exceptions thrown anywhere else (JDK, libraries, services) are
     * programming errors and stay a 500.
     */
    static boolean thrownByDomain(Throwable exception) {
        if (!(exception instanceof IllegalArgumentException) && !(exception instanceof IllegalStateException)) {
            return false;
        }
        if (exception.getCause() != null) {
            return false;
        }
        StackTraceElement[] trace = exception.getStackTrace();
        if (trace == null || trace.length == 0) {
            return false;
        }
        String origin = trace[0].getClassName();
        return origin.startsWith("ai.motoria.") && origin.contains(".domain.");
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
