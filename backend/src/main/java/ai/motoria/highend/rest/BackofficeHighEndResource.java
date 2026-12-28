package ai.motoria.highend.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.highend.domain.AdvisorRequestStatus;
import ai.motoria.highend.domain.CollectionStatus;
import ai.motoria.highend.domain.ReservationStatus;
import ai.motoria.highend.dto.HighEndRequests;
import ai.motoria.highend.dto.HighEndViews;
import ai.motoria.highend.service.AdvisorService;
import ai.motoria.highend.service.HighEndListingService;
import ai.motoria.highend.service.ReservationService;
import ai.motoria.highend.service.SegmentService;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * «Gama alta y colección» in the backoffice (add-gama-alta-coleccion): segment rules (ADMIN), why each listing is
 * high-end and manual decisions, collection approval, document and chassis/VIN checks, the specialist's appraisal and
 * inspection, the advisor's tray and the deposits. Refunding or applying a deposit moves money: ADMIN only.
 */
@Path("/backoffice/high-end")
@RolesAllowed({"BACKOFFICE", "ADMIN"})
@Produces(MediaType.APPLICATION_JSON)
public class BackofficeHighEndResource {

    @Inject
    SegmentService segmentService;

    @Inject
    HighEndListingService listingService;

    @Inject
    ReservationService reservationService;

    @Inject
    AdvisorService advisorService;

    // ---------- Rules ----------

    @GET
    @Path("/rules")
    public HighEndViews.Rules rules() {
        return segmentService.rules();
    }

    /** Saves the rules and evaluates every active listing again. */
    @Audited
    @PUT
    @Path("/rules")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public HighEndViews.Rules updateRules(@Valid @NotNull HighEndRequests.Rules request) {
        HighEndViews.Rules rules = segmentService.updateRules(request, AuditSubject.current());
        segmentService.evaluateAll();
        return rules;
    }

    @Audited
    @POST
    @Path("/evaluate")
    @RolesAllowed("ADMIN")
    public Map<String, Integer> evaluate() {
        return Map.of("evaluated", segmentService.evaluateAll());
    }

    // ---------- Segments ----------

    @GET
    @Path("/segments")
    public PageResponse<HighEndViews.BackofficeSegment> segments(@QueryParam("highEnd") Boolean highEnd,
                                                                 @QueryParam("collection") CollectionStatus collection,
                                                                 @QueryParam("overridden") @DefaultValue("false")
                                                                 boolean overridden,
                                                                 @QueryParam("page") @DefaultValue("0") int page,
                                                                 @QueryParam("size") @DefaultValue("20") int size) {
        return segmentService.search(highEnd, collection, overridden, Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    @GET
    @Path("/segments/{listingId}")
    public HighEndViews.BackofficeDetail detail(@PathParam("listingId") UUID listingId) {
        return listingService.backofficeDetail(listingId);
    }

    @Audited
    @PUT
    @Path("/segments/{listingId}/override")
    @Consumes(MediaType.APPLICATION_JSON)
    public HighEndViews.BackofficeDetail override(@PathParam("listingId") UUID listingId,
                                                  @Valid @NotNull HighEndRequests.ManualDecision request) {
        segmentService.override(listingId, request, AuditSubject.current());
        return listingService.backofficeDetail(listingId);
    }

    @Audited
    @POST
    @Path("/segments/{listingId}/collection-review")
    @Consumes(MediaType.APPLICATION_JSON)
    public HighEndViews.BackofficeDetail reviewCollection(@PathParam("listingId") UUID listingId,
                                                          @Valid @NotNull HighEndRequests.CollectionReview request) {
        segmentService.reviewCollection(listingId, request, AuditSubject.current());
        return listingService.backofficeDetail(listingId);
    }

    @Audited
    @POST
    @Path("/segments/{listingId}/chassis-vin")
    @Consumes(MediaType.APPLICATION_JSON)
    public HighEndViews.BackofficeDetail chassisVin(@PathParam("listingId") UUID listingId,
                                                    @Valid @NotNull HighEndRequests.ChassisVinCheck request) {
        return listingService.checkChassisVin(listingId, request, AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/segments/{listingId}/appraisals")
    @Consumes(MediaType.APPLICATION_JSON)
    public HighEndViews.BackofficeDetail appraisal(@PathParam("listingId") UUID listingId,
                                                   @Valid @NotNull HighEndRequests.Appraisal request) {
        return listingService.recordAppraisal(listingId, request, AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/segments/{listingId}/inspections")
    @Consumes(MediaType.APPLICATION_JSON)
    public HighEndViews.BackofficeDetail inspection(@PathParam("listingId") UUID listingId,
                                                    @Valid @NotNull HighEndRequests.Inspection request) {
        return listingService.recordInspection(listingId, request, AuditSubject.current());
    }

    @GET
    @Path("/documents/pending")
    public List<HighEndViews.Document> pendingDocuments() {
        return listingService.pendingDocuments();
    }

    @Audited
    @POST
    @Path("/documents/{documentId}/review")
    @Consumes(MediaType.APPLICATION_JSON)
    public HighEndViews.BackofficeDetail reviewDocument(@PathParam("documentId") UUID documentId,
                                                        @Valid @NotNull HighEndRequests.DocumentReview request) {
        return listingService.reviewDocument(documentId, request, AuditSubject.current());
    }

    // ---------- Deposits ----------

    @GET
    @Path("/reservations")
    public PageResponse<HighEndViews.Reservation> reservations(@QueryParam("status") ReservationStatus status,
                                                               @QueryParam("page") @DefaultValue("0") int page,
                                                               @QueryParam("size") @DefaultValue("20") int size) {
        return reservationService.search(status, Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    @Audited
    @POST
    @Path("/reservations/{reservationId}/refund")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public HighEndViews.Reservation refund(@PathParam("reservationId") UUID reservationId,
                                           @Valid @NotNull HighEndRequests.DepositDecision request) {
        return reservationService.refund(reservationId, request.reason(), AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/reservations/{reservationId}/apply")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public HighEndViews.Reservation apply(@PathParam("reservationId") UUID reservationId,
                                          @Valid @NotNull HighEndRequests.DepositDecision request) {
        return reservationService.apply(reservationId, request.reason(), AuditSubject.current());
    }

    // ---------- Advisor ----------

    @GET
    @Path("/advisor-requests")
    public PageResponse<HighEndViews.AdvisorRequest> advisorRequests(@QueryParam("status") AdvisorRequestStatus status,
                                                                     @QueryParam("page") @DefaultValue("0") int page,
                                                                     @QueryParam("size") @DefaultValue("20") int size) {
        return advisorService.search(status, Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    @Audited
    @POST
    @Path("/advisor-requests/{requestId}/handle")
    @Consumes(MediaType.APPLICATION_JSON)
    public HighEndViews.AdvisorRequest handle(@PathParam("requestId") UUID requestId,
                                              @Valid @NotNull HighEndRequests.HandleRequest request) {
        return advisorService.handle(requestId, request, AuditSubject.current());
    }
}
