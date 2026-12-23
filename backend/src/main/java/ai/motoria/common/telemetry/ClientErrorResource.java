package ai.motoria.common.telemetry;

import ai.motoria.common.security.DailyQuota;
import io.quarkus.logging.Log;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Receives the errors of the browser applications (broken screens, unhandled rejections, code chunks that failed to
 * load after a deployment) and writes them to the log with the deployment version and a correlation id, so they can
 * be found and counted with the rest of the logs. Nothing is stored and no third-party service is involved.
 *
 * <p>Public: a session may already be gone when a screen breaks. Abuse is bounded three ways: the body is at most
 * 64 KB ({@code RequestBodyLimits}), every field has a maximum size, and the calls are limited per client address by
 * the general rate limit plus the daily quota {@code client-error-reports}.
 */
@Path("/client-errors")
@PermitAll
public class ClientErrorResource {

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @DailyQuota(value = "client-error-reports", defaultLimit = 200)
    public Response report(@Valid @NotNull ClientErrorReport report) {
        Log.warnf("frontend.error app=%s release=%s kind=%s correlationId=%s reportId=%s path=%s language=%s "
                        + "occurredAt=%s name=%s message=%s stack=%s componentStack=%s userAgent=%s",
                report.app(), report.release(), report.kind(), report.correlationId(), report.reportId(),
                oneLine(report.path()), oneLine(report.language()), oneLine(report.occurredAt()),
                oneLine(report.name()), oneLine(report.message()), oneLine(report.stack()),
                oneLine(report.componentStack()), oneLine(report.userAgent()));
        return Response.noContent().build();
    }

    /**
     * The text comes from a browser: line breaks and other control characters are replaced so a report cannot forge
     * log lines (CWE-117). Line breaks of a stack trace become " | ".
     */
    static String oneLine(String value) {
        if (value == null || value.isBlank()) {
            return "-";
        }
        return value.strip().replaceAll("\\R+", " | ").replaceAll("\\p{Cntrl}", " ");
    }
}
