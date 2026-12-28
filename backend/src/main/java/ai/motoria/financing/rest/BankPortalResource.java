package ai.motoria.financing.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.financing.domain.CreditApplicationStatus;
import ai.motoria.financing.dto.FinancingViews.ApplicationView;
import ai.motoria.financing.dto.FinancingViews.BankApplicationView;
import ai.motoria.financing.dto.FinancingViews.BankView;
import ai.motoria.financing.dto.FinancingViews.DecisionRequest;
import ai.motoria.financing.dto.FinancingViews.ProductRequest;
import ai.motoria.financing.dto.FinancingViews.ProductView;
import ai.motoria.financing.dto.RemunerationViews.AgreementView;
import ai.motoria.financing.dto.RemunerationViews.CancellationRequest;
import ai.motoria.financing.dto.RemunerationViews.FormalizationRequest;
import ai.motoria.financing.dto.RemunerationViews.LeadDecisionRequest;
import ai.motoria.financing.dto.RemunerationViews.PriorContactRequest;
import ai.motoria.financing.dto.RemunerationViews.SettlementView;
import ai.motoria.financing.service.BankAgreementService;
import ai.motoria.financing.service.BankCatalogService;
import ai.motoria.financing.service.CreditLeadService;
import ai.motoria.financing.service.CreditStudyService;
import ai.motoria.financing.service.SettlementService;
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
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.UUID;

/**
 * Bank portal (add-estudio-crediticio D1, D5, D9 to D13): the operators of a bank load its conditions, see only the
 * requests sent to their bank with their qualification, record the decision, accept or reject the qualified requests,
 * document a prior contact, report the formalization or the cancellation, and see their agreement and settlements.
 */
@Path("/bank")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("BANK")
public class BankPortalResource {

    @Inject
    BankCatalogService catalogService;

    @Inject
    CreditStudyService creditStudyService;

    @Inject
    CreditLeadService creditLeadService;

    @Inject
    BankAgreementService agreementService;

    @Inject
    SettlementService settlementService;

    @GET
    @Path("/me")
    public BankView myBank() {
        return catalogService.myBank();
    }

    @Audited
    @POST
    @Path("/products")
    @Consumes(MediaType.APPLICATION_JSON)
    public ProductView addProduct(@Valid @NotNull ProductRequest request) {
        return catalogService.addMyProduct(request);
    }

    @Audited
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

    /** Opening a sent request puts it in review (explicit action: the GET above has no side effects). */
    @Audited
    @POST
    @Path("/credit-applications/{id}/review")
    public BankApplicationView review(@PathParam("id") UUID id) {
        return creditStudyService.startBankReview(id);
    }

    @Audited
    @POST
    @Path("/credit-applications/{id}/decision")
    @Consumes(MediaType.APPLICATION_JSON)
    public BankApplicationView decide(@PathParam("id") UUID id, @Valid @NotNull DecisionRequest request) {
        return creditStudyService.decide(id, request);
    }

    @Audited
    @POST
    @Path("/credit-applications/{id}/lead")
    @Consumes(MediaType.APPLICATION_JSON)
    public BankApplicationView lead(@PathParam("id") UUID id, @Valid @NotNull LeadDecisionRequest request) {
        return creditLeadService.decideLead(id, request);
    }

    @Audited
    @POST
    @Path("/credit-applications/{id}/prior-contact")
    @Consumes(MediaType.APPLICATION_JSON)
    public BankApplicationView priorContact(@PathParam("id") UUID id, @Valid @NotNull PriorContactRequest request) {
        return creditLeadService.priorContact(id, request);
    }

    @Audited
    @POST
    @Path("/credit-applications/{id}/formalization")
    @Consumes(MediaType.APPLICATION_JSON)
    public BankApplicationView formalize(@PathParam("id") UUID id, @Valid @NotNull FormalizationRequest request) {
        return creditLeadService.formalize(id, request);
    }

    @Audited
    @POST
    @Path("/credit-applications/{id}/cancellation")
    @Consumes(MediaType.APPLICATION_JSON)
    public BankApplicationView cancel(@PathParam("id") UUID id, @Valid CancellationRequest request) {
        return creditLeadService.cancel(id, request);
    }

    @GET
    @Path("/agreement")
    public AgreementView agreement() {
        return agreementService.mine();
    }

    @GET
    @Path("/settlements")
    public List<SettlementView> settlements() {
        return settlementService.mine();
    }

    @GET
    @Path("/settlements/{id}")
    public SettlementView settlement(@PathParam("id") UUID id) {
        return settlementService.myDetail(id);
    }

    @GET
    @Path("/settlements/{id}/csv")
    @Produces("text/csv")
    public Response settlementCsv(@PathParam("id") UUID id) {
        return csv(settlementService.myCsv(id), id);
    }

    static Response csv(String body, UUID id) {
        return Response.ok(body, "text/csv; charset=UTF-8")
                .header("Content-Disposition", "attachment; filename=\"liquidacion-" + id + ".csv\"").build();
    }
}
