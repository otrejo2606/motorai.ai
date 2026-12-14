package ai.motoria.promotion.rest;

import ai.motoria.promotion.service.SharePageService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * Open Graph page of a listing for link previews (add-promocion-redes, design D1). The web server sends crawlers
 * here; people follow the redirect to the portal.
 */
@Path("/share")
@PermitAll
public class ShareResource {

    @Inject
    SharePageService sharePageService;

    @GET
    @Path("/listings/{listingId}")
    @Produces(MediaType.TEXT_HTML + ";charset=UTF-8")
    public Response listing(@PathParam("listingId") UUID listingId) {
        return sharePageService.listingPage(listingId)
                .map(html -> Response.ok(html).header("Cache-Control", "public, max-age=600"))
                .orElseGet(() -> Response.status(Response.Status.NOT_FOUND).entity(sharePageService.notFoundPage())
                        .header("Cache-Control", "public, max-age=60"))
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; img-src https: http:")
                .build();
    }
}
