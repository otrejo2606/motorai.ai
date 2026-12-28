package ai.motoria.coverage.rest;

import ai.motoria.common.security.CurrentUser;
import ai.motoria.coverage.dto.CoverageRequests;
import ai.motoria.coverage.domain.RequestOrigin;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.dto.InsuranceQuoteRequests;
import ai.motoria.coverage.dto.InsuranceQuoteViews;
import ai.motoria.coverage.service.ClaimService;
import ai.motoria.coverage.service.IncludedWarrantyService;
import ai.motoria.coverage.service.InsuranceBrokerService;
import ai.motoria.coverage.service.InsuranceQuoteService;
import ai.motoria.coverage.service.MyCoverageService;
import ai.motoria.coverage.service.PartnerRequestService;
import io.quarkus.security.Authenticated;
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
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.UUID;

/**
 * «Mis respaldos» (add-respaldo-aliados): the buyer's requests, policies, warranties and claims, and the seller's
 * included warranty. Another person's request, warranty or claim answers 404.
 */
@Path("/me/coverage")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class MyCoverageResource {

    @Inject
    CurrentUser currentUser;

    @Inject
    MyCoverageService myCoverageService;

    @Inject
    PartnerRequestService requestService;

    @Inject
    ClaimService claimService;

    @Inject
    IncludedWarrantyService includedWarrantyService;

    @Inject
    InsuranceBrokerService insuranceBrokerService;

    @Inject
    InsuranceQuoteService insuranceQuoteService;

    @GET
    public CoverageViews.MyCoverage mine() {
        return myCoverageService.mine(currentUser.id());
    }

    @POST
    @Path("/requests")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(@Valid @NotNull CoverageRequests.CreateRequest request) {
        return Response.status(Response.Status.CREATED).entity(requestService.create(currentUser.id(), request)).build();
    }

    /**
     * «Solicitar contacto de …» (design D13): the request to the insurance broker with the client's authorization.
     * Public entry point of the service: the listing, the reports and «Mi Garaje» (origin MI_GARAJE) call it.
     */
    @POST
    @Path("/insurance-contact")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response insuranceContact(@Valid @NotNull CoverageRequests.BrokerContact request) {
        return Response.status(Response.Status.CREATED)
                .entity(insuranceBrokerService.requestContact(currentUser.id(), request)).build();
    }

    // ---------- D14: online insurance quote (main path; the contact above is the fallback) ----------

    @GET
    @Path("/insurance-quotes")
    public List<InsuranceQuoteViews.QuoteView> quotes() {
        return insuranceQuoteService.mine(currentUser.id());
    }

    /** The car from the listing, the report or «Mi Garaje», and the contact data of the profile. */
    @GET
    @Path("/insurance-quotes/prefill")
    public InsuranceQuoteViews.Prefill prefill(@QueryParam("origin") RequestOrigin origin,
                                               @QueryParam("listingId") UUID listingId,
                                               @QueryParam("verificationOrderId") UUID verificationOrderId,
                                               @QueryParam("reportToken") String reportToken,
                                               @QueryParam("inspectionId") UUID inspectionId) {
        return insuranceQuoteService.prefill(currentUser.id(), origin, listingId, verificationOrderId,
                reportToken == null || reportToken.length() > 100 ? null : reportToken, inspectionId);
    }

    @POST
    @Path("/insurance-quotes")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response quote(@Valid @NotNull InsuranceQuoteRequests.CreateQuote request) {
        return Response.status(Response.Status.CREATED)
                .entity(insuranceQuoteService.create(currentUser.id(), request)).build();
    }

    /** Short polling while the quote is QUOTING. */
    @GET
    @Path("/insurance-quotes/{quoteId}")
    public InsuranceQuoteViews.QuoteView quote(@PathParam("quoteId") UUID quoteId) {
        return insuranceQuoteService.mine(currentUser.id(), quoteId);
    }

    @POST
    @Path("/insurance-quotes/{quoteId}/options/{optionId}/choose")
    @Consumes(MediaType.WILDCARD)
    public InsuranceQuoteViews.QuoteView choose(@PathParam("quoteId") UUID quoteId,
                                                @PathParam("optionId") UUID optionId) {
        return insuranceQuoteService.choose(currentUser.id(), quoteId, optionId);
    }

    @POST
    @Path("/requests/{requestId}/offers/{offerId}/accept")
    @Consumes(MediaType.WILDCARD)
    public CoverageViews.RequestView accept(@PathParam("requestId") UUID requestId, @PathParam("offerId") UUID offerId) {
        return requestService.acceptOffer(currentUser.id(), requestId, offerId);
    }

    @POST
    @Path("/requests/{requestId}/withdraw")
    @Consumes(MediaType.WILDCARD)
    public CoverageViews.RequestView withdraw(@PathParam("requestId") UUID requestId) {
        return requestService.withdraw(currentUser.id(), requestId);
    }

    @POST
    @Path("/claims")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response report(@Valid @NotNull CoverageRequests.ReportClaim request) {
        return Response.status(Response.Status.CREATED).entity(claimService.report(currentUser.id(), request)).build();
    }

    @POST
    @Path("/claims/{claimId}/review")
    @Consumes(MediaType.WILDCARD)
    public CoverageViews.ClaimView review(@PathParam("claimId") UUID claimId) {
        return claimService.requestReview(currentUser.id(), claimId);
    }

    @GET
    @Path("/included-warranties")
    public List<CoverageViews.IncludedView> included(@QueryParam("listingId") UUID listingId) {
        return includedWarrantyService.mine(currentUser.id(), listingId);
    }

    @POST
    @Path("/included-warranties")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response enroll(@Valid @NotNull CoverageRequests.EnrollIncluded request) {
        return Response.status(Response.Status.CREATED)
                .entity(includedWarrantyService.enroll(currentUser.id(), request)).build();
    }
}
