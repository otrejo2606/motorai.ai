package ai.motoria.promotion.rest;

import ai.motoria.promotion.dto.PromotionViews;
import ai.motoria.promotion.service.PromotionGrants;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

/** Free featured credits of the signed-in person (add-captacion-mercado D7). */
@Path("/me/promotion-credits")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class PromotionCreditResource {

    @Inject
    PromotionGrants grants;

    @GET
    public List<PromotionViews.Credit> credits() {
        return grants.myCredits();
    }
}
