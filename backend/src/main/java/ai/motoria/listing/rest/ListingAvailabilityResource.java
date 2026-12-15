package ai.motoria.listing.rest;

import ai.motoria.listing.dto.ListingLifecycleViews.AvailabilityLink;
import ai.motoria.listing.dto.ListingLifecycleViews.SoldRequest;
import ai.motoria.listing.service.ListingAvailabilityService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * The one-click link of the "¿sigue disponible?" e-mail (add-captacion-mercado D1). Public: the signed token is the
 * credential. GET only describes; the portal page POSTs once the person confirms.
 */
@Path("/listing-availability/{token}")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
public class ListingAvailabilityResource {

    @Inject
    ListingAvailabilityService availabilityService;

    @GET
    public AvailabilityLink describe(@PathParam("token") String token) {
        return availabilityService.describe(token);
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public AvailabilityLink apply(@PathParam("token") String token, SoldRequest request) {
        return availabilityService.apply(token, request == null ? null : request.soldVia());
    }

    /** Same, without a body (confirming, or "ya lo vendí" without saying how). */
    @POST
    @Consumes(MediaType.WILDCARD)
    public AvailabilityLink applyWithoutBody(@PathParam("token") String token) {
        return availabilityService.apply(token, null);
    }
}
