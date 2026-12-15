package ai.motoria.financing.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.financing.domain.CreditApplicationStatus;
import ai.motoria.financing.dto.FinancingViews.ApplicationView;
import ai.motoria.financing.dto.FinancingViews.BankApplicationView;
import ai.motoria.financing.dto.FinancingViews.BankView;
import ai.motoria.financing.dto.FinancingViews.DecisionRequest;
import ai.motoria.financing.dto.FinancingViews.ProductRequest;
import ai.motoria.financing.dto.FinancingViews.ProductView;
import ai.motoria.financing.service.BankCatalogService;
import ai.motoria.financing.service.CreditStudyService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * Bank portal (add-estudio-crediticio D1, D5): the operators of a bank load its conditions, see only the requests
 * sent to their bank and record the decision.
 */
@Path("/bank")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("BANK")
public class BankPortalResource {

    @Inject
    BankCatalogService catalogService;

    @Inject
    CreditStudyService creditStudyService;

    @GET
    @Path("/me")
    public BankView myBank() {
        return catalogService.myBank();
    }

    @POST
    @Path("/products")
    @Consumes(MediaType.APPLICATION_JSON)
    public ProductView addProduct(@Valid @NotNull ProductRequest request) {
        return catalogService.addMyProduct(request);
    }

    @PUT
    @Path("/products/{productId}")
    @Consumes(MediaType.APPLICATION_JSON)
    public ProductView updateProduct(@PathParam("productId") UUID productId, @Valid @NotNull ProductRequest request) {
        return catalogService.updateMyProduct(productId, request);
    }

    @GET
    @Path("/credit-applications")
    public PageResponse<ApplicationView> applications(@QueryParam("status") CreditApplicationStatus status,
                                                      @QueryParam("page") @DefaultValue("0") int page,
                                                      @QueryParam("size") @DefaultValue("20") int size) {
        return creditStudyService.bankApplications(status, page, size);
    }

    @GET
    @Path("/credit-applications/{id}")
    public BankApplicationView application(@PathParam("id") UUID id) {
        return creditStudyService.bankApplication(id);
    }

    @POST
    @Path("/credit-applications/{id}/decision")
    @Consumes(MediaType.APPLICATION_JSON)
    public BankApplicationView decide(@PathParam("id") UUID id, @Valid @NotNull DecisionRequest request) {
        return creditStudyService.decide(id, request);
    }
}
