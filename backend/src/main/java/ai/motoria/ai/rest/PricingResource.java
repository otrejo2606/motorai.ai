package ai.motoria.ai.rest;

import ai.motoria.common.security.DailyQuota;
import ai.motoria.ai.dto.PricingRequests;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.service.ComparablesService;
import ai.motoria.ai.service.ComparisonService;
import ai.motoria.ai.service.FairPriceService;
import ai.motoria.ai.service.MarketPointsService;
import ai.motoria.ai.service.OwnershipCostService;
import ai.motoria.ai.service.PricingViewMapper;
import ai.motoria.ai.service.RecommendationService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * Buyer side of add-comparador-precio (design D10): fair price and alternatives of a published listing and the
 * side-by-side comparison are public, like the listing detail; the assistant needs a signed-in user because each call
 * may use the language model and is recorded.
 */
@Path("/pricing")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PricingResource {

    @Inject
    FairPriceService fairPriceService;

    @Inject
    ComparablesService comparablesService;

    @Inject
    ComparisonService comparisonService;

    @Inject
    RecommendationService recommendationService;

    @Inject
    MarketPointsService marketPointsService;

    @Inject
    OwnershipCostService ownershipCostService;

    /**
     * «Costo de uso estimado» (add-costo-de-uso): reference consumption, estimated fuel cost with its assumptions and
     * maintenance by service of a published listing. Public like the fair price; every part without data is absent.
     */
    @GET
    @Path("/listings/{listingId}/running-costs")
    @PermitAll
    public PricingViews.OwnershipCost runningCosts(@PathParam("listingId") UUID listingId) {
        return ownershipCostService.forListing(listingId);
    }

    /**
     * «Comparación de precios» (add-informe-vehiculo): anonymous points (price in colones, year, km) of the published
     * listings of the same make and model, for the scatter charts. Public like the fair price.
     */
    @GET
    @Path("/listings/{listingId}/market-points")
    @PermitAll
    public PricingViews.MarketPoints marketPoints(@PathParam("listingId") UUID listingId) {
        return marketPointsService.points(listingId);
    }

    @GET
    @Path("/listings/{listingId}/fair-price")
    @PermitAll
    public PricingViews.FairPrice fairPrice(@PathParam("listingId") UUID listingId) {
        return PricingViewMapper.fairPrice(fairPriceService.estimate(listingId));
    }

    @GET
    @Path("/listings/{listingId}/comparables")
    @PermitAll
    public PricingViews.Comparables comparables(@PathParam("listingId") UUID listingId) {
        return comparablesService.alternatives(listingId);
    }

    /**
     * {@code GET /pricing/compare?id=A&id=B[&id=C&id=D]}: 2 to 4 different published listings.
     */
    @GET
    @Path("/compare")
    @PermitAll
    public PricingViews.Comparison compare(@QueryParam("id") List<UUID> ids) {
        return comparisonService.compare(ids);
    }

    @POST
    @DailyQuota(value = "pricing-recommendations", defaultLimit = 20)
    @Path("/recommendations")
    @Authenticated
    public PricingViews.Recommendation recommend(@Valid @NotNull PricingRequests.Recommend request) {
        return recommendationService.recommend(request);
    }
}
