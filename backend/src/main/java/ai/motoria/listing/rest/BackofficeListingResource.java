package ai.motoria.listing.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.listing.dto.ListingResponse;
import ai.motoria.listing.dto.ListingSummaryResponse;
import ai.motoria.listing.dto.MileageReviewRequest;
import ai.motoria.listing.dto.ListingTrustSealResponse;
import ai.motoria.listing.dto.SuspendedTrustSealResponse;
import ai.motoria.listing.dto.TrustSealNoteRequest;
import ai.motoria.listing.service.ListingService;
import ai.motoria.listing.service.TrustSealService;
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

import java.util.UUID;

@Path("/backoffice/listings")
@RolesAllowed({"BACKOFFICE", "ADMIN"})
@Produces(MediaType.APPLICATION_JSON)
public class BackofficeListingResource {

    @Inject
    ListingService listingService;

    @GET
    public PageResponse<ListingSummaryResponse> list(@QueryParam("status") ListingStatus status,
                                                     @QueryParam("page") @DefaultValue("0") int page,
                                                     @QueryParam("size") @DefaultValue("20") int size) {
        return listingService.listForBackoffice(status, page, size);
    }

    @Inject
    TrustSealService trustSealService;

    /** Re-reads the evidence of the «Motoria Trust Verified» seal now instead of waiting for the job. */
    @Audited
    @POST
    @Path("/{listingId}/trust-seal/refresh")
    public ListingTrustSealResponse refreshTrustSeal(@PathParam("listingId") UUID listingId) {
        return ListingTrustSealResponse.of(trustSealService.refresh(listingId), true);
    }

    /** add-sello-trust-verified D7: the professional review queue, listings whose seal is suspended. */
    @GET
    @Path("/trust-seals/suspended")
    public PageResponse<SuspendedTrustSealResponse> suspendedTrustSeals(@QueryParam("page") @DefaultValue("0") int page,
                                                                       @QueryParam("size") @DefaultValue("20") int size) {
        return trustSealService.suspended(page, size);
    }

    /** A damage appeared after the last review: the seal is suspended until a newer inspection. */
    @Audited
    @POST
    @Path("/{listingId}/trust-seal/damage-report")
    @Consumes(MediaType.APPLICATION_JSON)
    public ListingTrustSealResponse reportTrustSealDamage(@PathParam("listingId") UUID listingId,
                                                         @Valid @NotNull TrustSealNoteRequest request) {
        return ListingTrustSealResponse.of(trustSealService.reportDamage(listingId, request.note()), true);
    }

    /** Lifts the suspension with a note after the professional review; the codes stay visible as observations. */
    @Audited
    @POST
    @Path("/{listingId}/trust-seal/lift")
    @Consumes(MediaType.APPLICATION_JSON)
    public ListingTrustSealResponse liftTrustSeal(@PathParam("listingId") UUID listingId,
                                                  @Valid @NotNull TrustSealNoteRequest request) {
        return ListingTrustSealResponse.of(trustSealService.lift(listingId, request.note()), true);
    }

    /**
     * Kilometraje por verificar: the analyst accepts or rejects the seller's explanation, or closes the inconsistency
     * with a note. While it is open the listing does not get the trust seal.
     */
    @Audited
    @POST
    @Path("/{listingId}/mileage-review")
    @Consumes(MediaType.APPLICATION_JSON)
    public ListingResponse reviewMileage(@PathParam("listingId") UUID listingId,
                                         @Valid @NotNull MileageReviewRequest request) {
        trustSealService.reviewMileage(listingId, request.decision(), request.note());
        return listingService.getById(listingId);
    }
}
