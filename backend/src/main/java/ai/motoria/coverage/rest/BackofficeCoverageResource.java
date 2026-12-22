package ai.motoria.coverage.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.coverage.domain.ClaimStatus;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.IncludedWarrantyStatus;
import ai.motoria.coverage.domain.InsuranceQuoteStatus;
import ai.motoria.coverage.domain.RequestStatus;
import ai.motoria.coverage.dto.CoverageRequests;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.dto.InsuranceQuoteRequests;
import ai.motoria.coverage.dto.InsuranceQuoteViews;
import ai.motoria.coverage.service.ClaimService;
import ai.motoria.coverage.service.FinancingMirror;
import ai.motoria.coverage.service.IncludedWarrantyService;
import ai.motoria.coverage.service.InsuranceQuoteService;
import ai.motoria.coverage.service.PartnerAdminService;
import ai.motoria.coverage.service.PartnerRequestService;
import ai.motoria.coverage.service.ReconciliationService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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

import java.util.List;
import java.util.UUID;

/**
 * Backoffice of add-respaldo-aliados (pilot with the manual adapter, design D7): partners and agreements (ADMIN),
 * the request tray with the partner's quotes and issues, the claims tray with its target times, the included
 * warranties and the monthly reconciliation.
 */
@Path("/backoffice/coverage")
@RolesAllowed({"BACKOFFICE", "ADMIN"})
@Produces(MediaType.APPLICATION_JSON)
public class BackofficeCoverageResource {

    @Inject
    PartnerAdminService adminService;

    @Inject
    PartnerRequestService requestService;

    @Inject
    FinancingMirror financingMirror;

    @Inject
    ClaimService claimService;

    @Inject
    ReconciliationService reconciliationService;

    @Inject
    IncludedWarrantyService includedWarrantyService;

    @Inject
    InsuranceQuoteService quoteService;

    // ---------- D14: online insurance quotes ----------

    @GET
    @Path("/insurance-quotes")
    public PageResponse<InsuranceQuoteViews.QuoteView> quotes(@QueryParam("status") InsuranceQuoteStatus status,
                                                              @QueryParam("page") @DefaultValue("0") int page,
                                                              @QueryParam("size") @DefaultValue("20") int size) {
        return quoteService.tray(status, page, size);
    }

    @GET
    @Path("/insurance-quotes/counts")
    public InsuranceQuoteViews.QuoteCounts quoteCounts() {
        return quoteService.counts();
    }

    @GET
    @Path("/insurance-quotes/{quoteId}")
    public InsuranceQuoteViews.BackofficeQuote quote(@PathParam("quoteId") UUID quoteId) {
        return quoteService.detail(quoteId);
    }

    /** Manual adapter: the options the broker sent. */
    @Audited
    @POST
    @Path("/insurance-quotes/{quoteId}/options")
    @Consumes(MediaType.APPLICATION_JSON)
    public InsuranceQuoteViews.BackofficeQuote loadQuoteOptions(@PathParam("quoteId") UUID quoteId,
                                                                @Valid @NotNull InsuranceQuoteRequests.LoadOptions data) {
        return quoteService.loadOptions(quoteId, data);
    }

    @Audited
    @POST
    @Path("/insurance-quotes/{quoteId}/fail")
    @Consumes(MediaType.APPLICATION_JSON)
    public InsuranceQuoteViews.BackofficeQuote failQuote(@PathParam("quoteId") UUID quoteId,
                                                         @Valid @NotNull InsuranceQuoteRequests.FailQuote data) {
        return quoteService.markFailed(quoteId, data);
    }

    // ---------- Partners and agreements ----------

    @GET
    @Path("/partners")
    public List<CoverageViews.PartnerView> partners() {
        return adminService.partners();
    }

    @Audited
    @POST
    @Path("/partners")
    @RolesAllowed("ADMIN")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.PartnerView createPartner(@Valid @NotNull CoverageRequests.SavePartner data) {
        return adminService.createPartner(data);
    }

    @Audited
    @PUT
    @Path("/partners/{partnerId}")
    @RolesAllowed("ADMIN")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.PartnerView updatePartner(@PathParam("partnerId") UUID partnerId,
                                                   @Valid @NotNull CoverageRequests.SavePartner data) {
        return adminService.updatePartner(partnerId, data);
    }

    @GET
    @Path("/agreements")
    public List<CoverageViews.AgreementView> agreements(@QueryParam("partnerId") UUID partnerId) {
        return adminService.agreements(partnerId);
    }

    @Audited
    @POST
    @Path("/agreements")
    @RolesAllowed("ADMIN")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.AgreementView createAgreement(@Valid @NotNull CoverageRequests.SaveAgreement data) {
        return adminService.createAgreement(data);
    }

    @Audited
    @PUT
    @Path("/agreements/{agreementId}")
    @RolesAllowed("ADMIN")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.AgreementView updateAgreement(@PathParam("agreementId") UUID agreementId,
                                                       @Valid @NotNull CoverageRequests.SaveAgreement data) {
        return adminService.updateAgreement(agreementId, data);
    }

    // ---------- Requests ----------

    @GET
    @Path("/requests")
    public PageResponse<CoverageViews.RequestView> requests(@QueryParam("product") CoverageProduct product,
                                                            @QueryParam("status") RequestStatus status,
                                                            @QueryParam("page") @DefaultValue("0") int page,
                                                            @QueryParam("size") @DefaultValue("20") int size) {
        return requestService.tray(product, status, page, size);
    }

    /** Requests by status and, for insurance, requests, quotes, policies and renewals measured separately. */
    @GET
    @Path("/requests/counts")
    public CoverageViews.RequestCounts counts(@QueryParam("product") CoverageProduct product) {
        return requestService.counts(product);
    }

    @GET
    @Path("/requests/{requestId}")
    public CoverageViews.BackofficeRequest request(@PathParam("requestId") UUID requestId) {
        return requestService.detail(requestId);
    }

    @Audited
    @POST
    @Path("/requests/{requestId}/transition")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.BackofficeRequest transition(@PathParam("requestId") UUID requestId,
                                                      @Valid @NotNull CoverageRequests.Transition change) {
        return requestService.transition(requestId, change);
    }

    @Audited
    @POST
    @Path("/requests/{requestId}/offers")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.BackofficeRequest offer(@PathParam("requestId") UUID requestId,
                                                 @Valid @NotNull CoverageRequests.AddOffer offer) {
        return requestService.addOffer(requestId, offer);
    }

    @Audited
    @PUT
    @Path("/requests/{requestId}/partner-decision")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.BackofficeRequest decision(@PathParam("requestId") UUID requestId,
                                                    @Valid @NotNull CoverageRequests.PartnerDecision decision) {
        return requestService.partnerDecision(requestId, decision.note());
    }

    @Audited
    @PUT
    @Path("/requests/{requestId}/prior-customer")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.BackofficeRequest priorCustomer(@PathParam("requestId") UUID requestId,
                                                         @Valid @NotNull CoverageRequests.PriorCustomer data) {
        return requestService.priorCustomer(requestId, data.priorCustomer());
    }

    @Audited
    @POST
    @Path("/requests/{requestId}/issue")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.BackofficeRequest issue(@PathParam("requestId") UUID requestId,
                                                 @Valid @NotNull CoverageRequests.Issue data) {
        return requestService.issue(requestId, data);
    }

    @Audited
    @POST
    @Path("/requests/{requestId}/disburse")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.BackofficeRequest disburse(@PathParam("requestId") UUID requestId,
                                                    @Valid @NotNull CoverageRequests.Disburse data) {
        financingMirror.disburse(requestId, data.amount(), data.currency());
        return requestService.detail(requestId);
    }

    // ---------- Claims ----------

    @GET
    @Path("/claims")
    public PageResponse<CoverageViews.ClaimView> claims(@QueryParam("status") ClaimStatus status,
                                                        @QueryParam("overdue") @DefaultValue("false") boolean overdue,
                                                        @QueryParam("page") @DefaultValue("0") int page,
                                                        @QueryParam("size") @DefaultValue("20") int size) {
        return claimService.tray(status, overdue, page, size);
    }

    @GET
    @Path("/claims/{claimId}")
    public CoverageViews.BackofficeClaim claim(@PathParam("claimId") UUID claimId) {
        return claimService.detail(claimId);
    }

    @Audited
    @POST
    @Path("/claims/{claimId}/move")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.BackofficeClaim move(@PathParam("claimId") UUID claimId,
                                              @Valid @NotNull CoverageRequests.MoveClaim data) {
        return claimService.move(claimId, data);
    }

    // ---------- Reconciliation ----------

    @GET
    @Path("/reconciliations")
    public List<CoverageViews.ReconciliationView> reconciliations(
            @QueryParam("period") @NotNull @Pattern(regexp = "^[0-9]{4}-(0[1-9]|1[0-2])$") String period) {
        return reconciliationService.list(period);
    }

    @Audited
    @POST
    @Path("/reconciliations/generate")
    @Consumes(MediaType.APPLICATION_JSON)
    public List<CoverageViews.ReconciliationView> generate(@Valid @NotNull CoverageRequests.Generate data) {
        return reconciliationService.generate(data.period(), data.partnerId());
    }

    @GET
    @Path("/reconciliations/{reconciliationId}")
    public CoverageViews.ReconciliationView reconciliation(@PathParam("reconciliationId") UUID id) {
        return reconciliationService.detail(id);
    }

    @Audited
    @POST
    @Path("/reconciliations/{reconciliationId}/move")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.ReconciliationView moveReconciliation(@PathParam("reconciliationId") UUID id,
                                                               @Valid @NotNull CoverageRequests.MoveReconciliation data) {
        return reconciliationService.move(id, data.to(), data.note());
    }

    @Audited
    @PUT
    @Path("/reconciliations/{reconciliationId}/lines/{lineId}")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.ReconciliationView answer(@PathParam("reconciliationId") UUID id,
                                                   @PathParam("lineId") UUID lineId,
                                                   @Valid @NotNull CoverageRequests.AnswerLine data) {
        return reconciliationService.answerLine(id, lineId, data.status(), data.note());
    }

    // ---------- Included warranties ----------

    @GET
    @Path("/included-warranties")
    public PageResponse<CoverageViews.BackofficeIncluded> included(@QueryParam("status") IncludedWarrantyStatus status,
                                                                   @QueryParam("page") @DefaultValue("0") int page,
                                                                   @QueryParam("size") @DefaultValue("20") int size) {
        return includedWarrantyService.tray(status, page, size);
    }

    @Audited
    @POST
    @Path("/included-warranties/{warrantyId}/sale")
    @Consumes(MediaType.APPLICATION_JSON)
    public CoverageViews.BackofficeIncluded sale(@PathParam("warrantyId") UUID warrantyId,
                                                 @Valid @NotNull CoverageRequests.RegisterSale data) {
        return includedWarrantyService.registerSale(warrantyId, data);
    }

    @Audited
    @POST
    @Path("/included-warranties/{warrantyId}/premium-paid")
    @Consumes(MediaType.WILDCARD)
    public CoverageViews.BackofficeIncluded premiumPaid(@PathParam("warrantyId") UUID warrantyId) {
        return includedWarrantyService.markPremiumPaid(warrantyId);
    }

    @Audited
    @POST
    @Path("/included-warranties/{warrantyId}/refresh")
    @Consumes(MediaType.WILDCARD)
    public CoverageViews.BackofficeIncluded refresh(@PathParam("warrantyId") UUID warrantyId) {
        return includedWarrantyService.refreshOne(warrantyId);
    }
}
