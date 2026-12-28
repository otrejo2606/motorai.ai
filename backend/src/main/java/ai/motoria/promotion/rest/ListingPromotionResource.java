package ai.motoria.promotion.rest;

import ai.motoria.common.security.Roles;
import ai.motoria.promotion.dto.PromotionRequests;
import ai.motoria.promotion.dto.PromotionViews;
import ai.motoria.promotion.service.PromotionService;
import ai.motoria.promotion.service.PromotionGrants;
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
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.UUID;

/**
 * Featured placement bought by the owner of the listing (add-promocion-redes, design D2).
 */
@Path("/listings/{listingId}/promotions")
@RolesAllowed({Roles.SELLER, Roles.DEALER, Roles.ADMIN})
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ListingPromotionResource {

    @Inject
    PromotionService promotionService;

    @Inject
    PromotionGrants promotionGrants;

    @POST
    public Response create(@PathParam("listingId") UUID listingId,
                           @Valid @NotNull PromotionRequests.CreatePromotion request) {
        return Response.status(Response.Status.CREATED).entity(promotionService.create(listingId, request)).build();
    }

    @GET
    public List<PromotionViews.Promotion> list(@PathParam("listingId") UUID listingId) {
        return promotionService.listForListing(listingId);
    }

    /** add-captacion-mercado D7: use a free featured credit on this listing. */
    @POST
    @Path("/redeem")
    public PromotionViews.Promotion redeem(@PathParam("listingId") UUID listingId,
                                           @Valid @NotNull PromotionRequests.RedeemCredit request) {
        return promotionGrants.redeem(listingId, request.creditId());
    }
}
