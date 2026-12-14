package ai.motoria.promotion.rest;

import ai.motoria.promotion.dto.PromotionViews;
import ai.motoria.promotion.service.PromotionService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Public prices of the featured placement (add-promocion-redes): the same data the portal shows before login.
 */
@Path("/promotions")
@Produces(MediaType.APPLICATION_JSON)
public class PromotionResource {

    @Inject
    PromotionService promotionService;

    @GET
    @Path("/options")
    @PermitAll
    public PromotionViews.Options options() {
        return promotionService.options();
    }
}
