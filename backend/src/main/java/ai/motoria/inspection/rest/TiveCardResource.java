package ai.motoria.inspection.rest;

import ai.motoria.common.security.DailyQuota;
import ai.motoria.inspection.dto.TiveViews;
import ai.motoria.inspection.service.TiveCardService;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * add-lectura-tive-dekra: the TIVE card of DEKRA of a listing. Only the seller uploads it; the public sees the
 * confirmed card without plate, VIN or card number.
 */
@Path("/listings/{listingId}/tive")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class TiveCardResource {

    @Inject
    TiveCardService tiveCardService;

    @GET
    @PermitAll
    public TiveViews.ListingTive get(@PathParam("listingId") UUID listingId) {
        return tiveCardService.forListing(listingId);
    }

    /** What the card says and how it compares with the listing; nothing is saved. */
    @POST
    @DailyQuota(value = "tive-previews", defaultLimit = 10)
    @Path("/preview")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public TiveViews.Preview preview(@PathParam("listingId") UUID listingId,
                                     @Valid @NotNull TiveViews.CardInput request) {
        return tiveCardService.preview(listingId, request);
    }

    /** Sends the card to the backoffice review; the file is kept as private evidence. */
    @POST
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public TiveViews.Card submit(@PathParam("listingId") UUID listingId,
                                 @Valid @NotNull TiveViews.SubmitRequest request) {
        return tiveCardService.submit(listingId, request);
    }
}
