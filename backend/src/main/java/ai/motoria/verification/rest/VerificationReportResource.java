package ai.motoria.verification.rest;

import ai.motoria.verification.service.VerificationOrderService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Shared report of a verification order (add-orden-verificacion, design D5): public and read only for whoever holds the
 * link, never indexed nor cached. A malformed, unknown, revoked or expired token answers 404.
 */
@Path("/verification-reports")
@Produces(MediaType.APPLICATION_JSON)
public class VerificationReportResource {

    @Inject
    VerificationOrderService service;

    @GET
    @Path("/{token}")
    @PermitAll
    public Response report(@PathParam("token") String token) {
        return Response.ok(service.sharedReport(token))
                .header("X-Robots-Tag", "noindex, nofollow")
                .header("Cache-Control", "no-store")
                .header("Referrer-Policy", "no-referrer")
                .build();
    }
}
