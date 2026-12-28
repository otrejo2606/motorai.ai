package ai.motoria.ai.rest;

import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.service.PricingInferenceQueryService;
import ai.motoria.common.dto.PageResponse;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * Audit of the fair prices and recommendations recorded in ai_inference, and the parameters in force (read only).
 * BACKOFFICE and ADMIN (add-comparador-precio, design D9).
 */
@Path("/backoffice/pricing")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficePricingResource {

    @Inject
    PricingInferenceQueryService pricingInferenceQueryService;

    @GET
    @Path("/inferences")
    public PageResponse<PricingViews.InferenceSummary> inferences(
            @QueryParam("useCase") String useCase,
            @QueryParam("subject") UUID subject,
            @QueryParam("page") @DefaultValue("0") int page,
            @QueryParam("size") @DefaultValue("20") int size) {
        return pricingInferenceQueryService.list(useCase, subject, page, size);
    }

    @GET
    @Path("/inferences/{id}")
    public PricingViews.InferenceDetail inference(@PathParam("id") UUID id) {
        return pricingInferenceQueryService.detail(id);
    }

    @GET
    @Path("/parameters")
    public PricingViews.Parameters parameters() {
        return pricingInferenceQueryService.parameters();
    }
}
