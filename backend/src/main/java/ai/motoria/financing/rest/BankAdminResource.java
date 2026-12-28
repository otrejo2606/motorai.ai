package ai.motoria.financing.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.financing.domain.CreditApplicationStatus;
import ai.motoria.financing.dto.FinancingViews.BankRequest;
import ai.motoria.financing.dto.FinancingViews.BankView;
import ai.motoria.financing.dto.FinancingViews.OperatorRequest;
import ai.motoria.financing.dto.FinancingViews.OversightItem;
import ai.motoria.financing.dto.FinancingViews.ProductRequest;
import ai.motoria.financing.dto.FinancingViews.ProductView;
import ai.motoria.financing.dto.RemunerationViews.AgreementDefaults;
import ai.motoria.financing.dto.RemunerationViews.AgreementRequest;
import ai.motoria.financing.dto.RemunerationViews.AgreementView;
import ai.motoria.financing.dto.RemunerationViews.GenerateRequest;
import ai.motoria.financing.dto.RemunerationViews.ReconcileRequest;
import ai.motoria.financing.dto.RemunerationViews.SettlementView;
import ai.motoria.financing.service.BankAgreementService;
import ai.motoria.financing.service.BankCatalogService;
import ai.motoria.financing.service.CreditStudyService;
import ai.motoria.financing.service.SettlementService;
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
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.UUID;

/**
 * Backoffice of the credit study (add-estudio-crediticio D1, D2, D12, D13): ADMIN registers banks, their operators,
 * their products and their remuneration agreement; BACKOFFICE follows the requests (with their qualification) without
 * seeing income or contact data, and works the monthly settlements (detail, CSV, reconciled).
 */
@Path("/admin/financing")
@Produces(MediaType.APPLICATION_JSON)
public class BankAdminResource {

    @Inject
    BankCatalogService catalogService;

    @Inject
    CreditStudyService creditStudyService;

    @Inject
    BankAgreementService agreementService;

    @Inject
    SettlementService settlementService;

    @GET
    @Path("/banks")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public List<BankView> banks() {
        return catalogService.list();
    }

    @Audited
    @POST
    @Path("/banks")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public BankView create(@Valid @NotNull BankRequest request) {
        return catalogService.create(request);
    }

    @Audited
    @PUT
    @Path("/banks/{bankId}")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public BankView update(@PathParam("bankId") UUID bankId, @Valid @NotNull BankRequest request) {
        return catalogService.update(bankId, request);
    }

    @Audited
    @POST
    @Path("/banks/{bankId}/operators")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public BankView addOperator(@PathParam("bankId") UUID bankId, @Valid @NotNull OperatorRequest request) {
        return catalogService.addOperator(bankId, request);
    }

    @Audited
    @DELETE
    @Path("/banks/{bankId}/operators/{userId}")
    @RolesAllowed("ADMIN")
    public BankView removeOperator(@PathParam("bankId") UUID bankId, @PathParam("userId") UUID userId) {
        return catalogService.removeOperator(bankId, userId);
    }

    @Audited
    @POST
    @Path("/banks/{bankId}/products")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public ProductView addProduct(@PathParam("bankId") UUID bankId, @Valid @NotNull ProductRequest request) {
        return catalogService.addProduct(bankId, request);
    }

    @Audited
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

    @GET
    @Path("/agreement-defaults")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public AgreementDefaults agreementDefaults() {
        return agreementService.defaults();
    }

    @GET
    @Path("/banks/{bankId}/agreement")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public AgreementView agreement(@PathParam("bankId") UUID bankId) {
        return agreementService.of(bankId);
    }

    @Audited
    @PUT
    @Path("/banks/{bankId}/agreement")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public AgreementView saveAgreement(@PathParam("bankId") UUID bankId, @Valid @NotNull AgreementRequest request) {
        return agreementService.save(bankId, request);
    }

    @GET
    @Path("/settlements")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public List<SettlementView> settlements(@QueryParam("period") String period, @QueryParam("bankId") UUID bankId) {
        return settlementService.list(period == null || period.isBlank() ? null : period, bankId);
    }

    @Audited
    @POST
    @Path("/settlements/generate")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public List<SettlementView> generate(@Valid @NotNull GenerateRequest request) {
        return settlementService.generateNow(request.period());
    }

    @GET
    @Path("/settlements/{id}")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public SettlementView settlement(@PathParam("id") UUID id) {
        return settlementService.detail(id);
    }

    @GET
    @Path("/settlements/{id}/csv")
    @Produces("text/csv")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public Response settlementCsv(@PathParam("id") UUID id) {
        return BankPortalResource.csv(settlementService.csv(id), id);
    }

    @Audited
    @POST
    @Path("/settlements/{id}/reconcile")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public SettlementView reconcile(@PathParam("id") UUID id, @Valid ReconcileRequest request) {
        return settlementService.reconcile(id, request == null ? null : request.note());
    }
}
