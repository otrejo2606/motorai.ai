package ai.motoria.financing.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.financing.domain.CreditApplicationStatus;
import ai.motoria.financing.dto.FinancingViews.BankRequest;
import ai.motoria.financing.dto.FinancingViews.BankView;
import ai.motoria.financing.dto.FinancingViews.OperatorRequest;
import ai.motoria.financing.dto.FinancingViews.OversightItem;
import ai.motoria.financing.dto.FinancingViews.ProductRequest;
import ai.motoria.financing.dto.FinancingViews.ProductView;
import ai.motoria.financing.service.BankCatalogService;
import ai.motoria.financing.service.CreditStudyService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * Backoffice of the credit study (add-estudio-crediticio D1, D2): ADMIN registers banks, their operators and their
 * products; BACKOFFICE follows the requests without seeing income or contact data.
 */
@Path("/admin/financing")
@Produces(MediaType.APPLICATION_JSON)
public class BankAdminResource {

    @Inject
    BankCatalogService catalogService;

    @Inject
    CreditStudyService creditStudyService;

    @GET
    @Path("/banks")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public List<BankView> banks() {
        return catalogService.list();
    }

    @POST
    @Path("/banks")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public BankView create(@Valid @NotNull BankRequest request) {
        return catalogService.create(request);
    }

    @PUT
    @Path("/banks/{bankId}")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public BankView update(@PathParam("bankId") UUID bankId, @Valid @NotNull BankRequest request) {
        return catalogService.update(bankId, request);
    }

    @POST
    @Path("/banks/{bankId}/operators")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public BankView addOperator(@PathParam("bankId") UUID bankId, @Valid @NotNull OperatorRequest request) {
        return catalogService.addOperator(bankId, request);
    }

    @DELETE
    @Path("/banks/{bankId}/operators/{userId}")
    @RolesAllowed("ADMIN")
    public BankView removeOperator(@PathParam("bankId") UUID bankId, @PathParam("userId") UUID userId) {
        return catalogService.removeOperator(bankId, userId);
    }

    @POST
    @Path("/banks/{bankId}/products")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public ProductView addProduct(@PathParam("bankId") UUID bankId, @Valid @NotNull ProductRequest request) {
        return catalogService.addProduct(bankId, request);
    }

    @PUT
    @Path("/loan-products/{productId}")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public ProductView updateProduct(@PathParam("productId") UUID productId, @Valid @NotNull ProductRequest request) {
        return catalogService.updateProduct(productId, request);
    }

    @GET
    @Path("/credit-applications")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public PageResponse<OversightItem> applications(@QueryParam("status") CreditApplicationStatus status,
                                                    @QueryParam("page") @DefaultValue("0") int page,
                                                    @QueryParam("size") @DefaultValue("20") int size) {
        return creditStudyService.oversight(status, page, size);
    }
}
