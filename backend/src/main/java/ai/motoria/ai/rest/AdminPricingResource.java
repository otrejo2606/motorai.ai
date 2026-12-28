package ai.motoria.ai.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.ai.dto.PricingRequests;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.service.MaintenancePlanService;
import ai.motoria.ai.service.ReferencePriceService;
import ai.motoria.ai.service.RunningCostService;
import ai.motoria.common.dto.PageResponse;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * Manual load of reference prices (cold start) and of consumption and maintenance data (add-comparador-precio, design
 * D3 and D8). ADMIN only; the audit columns record who loaded and who retired each value.
 */
@Path("/admin/pricing")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMIN")
public class AdminPricingResource {

    @Inject
    ReferencePriceService referencePriceService;

    @Inject
    RunningCostService runningCostService;

    @Inject
    MaintenancePlanService maintenancePlanService;

    @GET
    @Path("/reference-prices")
    public PageResponse<PricingViews.ReferencePriceView> referencePrices(
            @QueryParam("country") String country,
            @QueryParam("activeOnly") @DefaultValue("false") boolean activeOnly,
            @QueryParam("page") @DefaultValue("0") int page,
            @QueryParam("size") @DefaultValue("20") int size) {
        return referencePriceService.list(country, activeOnly, page, size);
    }

    @Audited
    @POST
    @Path("/reference-prices")
    public Response createReferencePrice(@Valid @NotNull PricingRequests.CreateReferencePrice request) {
        return Response.status(Response.Status.CREATED).entity(referencePriceService.create(request)).build();
    }

    /**
     * Bulk load (CSV import of the backoffice): all rows or none, see
     * {@link ReferencePriceService#importAll(PricingRequests.ImportReferencePrices)}.
     */
    @Audited
    @POST
    @Path("/reference-prices/import")
    public PricingViews.ImportResult importReferencePrices(
            @Valid @NotNull PricingRequests.ImportReferencePrices request) {
        return referencePriceService.importAll(request);
    }

    @Audited
    @POST
    @Path("/reference-prices/{id}/deactivate")
    public PricingViews.ReferencePriceView deactivateReferencePrice(@PathParam("id") UUID id) {
        return referencePriceService.deactivate(id);
    }

    @GET
    @Path("/running-costs")
    public PageResponse<PricingViews.RunningCostView> runningCosts(
            @QueryParam("country") String country,
            @QueryParam("activeOnly") @DefaultValue("false") boolean activeOnly,
            @QueryParam("page") @DefaultValue("0") int page,
            @QueryParam("size") @DefaultValue("20") int size) {
        return runningCostService.list(country, activeOnly, page, size);
    }

    @Audited
    @POST
    @Path("/running-costs")
    public Response createRunningCost(@Valid @NotNull PricingRequests.CreateRunningCost request) {
        return Response.status(Response.Status.CREATED).entity(runningCostService.create(request)).build();
    }

    @Audited
    @POST
    @Path("/running-costs/{id}/deactivate")
    public PricingViews.RunningCostView deactivateRunningCost(@PathParam("id") UUID id) {
        return runningCostService.deactivate(id);
    }

    /** Values in force of «Costo de uso estimado» (fuel prices and assumed distance), read only. */
    @GET
    @Path("/running-costs/config")
    public PricingViews.OwnershipCostConfig ownershipCostConfig() {
        return maintenancePlanService.config();
    }

    @GET
    @Path("/maintenance-plans")
    public PageResponse<PricingViews.MaintenancePlanView> maintenancePlans(
            @QueryParam("country") String country,
            @QueryParam("activeOnly") @DefaultValue("false") boolean activeOnly,
            @QueryParam("page") @DefaultValue("0") int page,
            @QueryParam("size") @DefaultValue("20") int size) {
        return maintenancePlanService.list(country, activeOnly, page, size);
    }

    @Audited
    @POST
    @Path("/maintenance-plans")
    public Response createMaintenancePlan(@Valid @NotNull PricingRequests.CreateMaintenancePlan request) {
        return Response.status(Response.Status.CREATED).entity(maintenancePlanService.create(request)).build();
    }

    @Audited
    @POST
    @Path("/maintenance-plans/{id}/deactivate")
    public PricingViews.MaintenancePlanView deactivateMaintenancePlan(@PathParam("id") UUID id) {
        return maintenancePlanService.deactivate(id);
    }
}
