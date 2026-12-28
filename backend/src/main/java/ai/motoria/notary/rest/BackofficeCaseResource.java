package ai.motoria.notary.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.security.Roles;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.EventView;
import ai.motoria.notary.dto.NotaryCaseDtos.FeeReviewRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.HeldFeesDecisionRequest;
import ai.motoria.notary.service.BackofficeCaseService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/** Notarial files and their log in the backoffice (add-modulo-notarios D11). */
@Path("/backoffice/notary-cases")
@RolesAllowed({Roles.BACKOFFICE, Roles.ADMIN})
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class BackofficeCaseResource {

    @Inject
    BackofficeCaseService service;

    @GET
    @Path("/{id}")
    public CaseDetail get(@PathParam("id") UUID id) {
        return service.get(id);
    }

    @GET
    @Path("/{id}/events")
    public List<EventView> events(@PathParam("id") UUID id) {
        return service.events(id);
    }

    @Audited
    @POST
    @Path("/{id}/fees/review")
    public CaseDetail reviewFees(@PathParam("id") UUID id, @Valid @NotNull FeeReviewRequest request) {
        return service.reviewFees(id, request.approve(), request.reason());
    }

    /** Moves money (refund) or releases it to the notary: an ADMIN decision, like the other refunds. */
    @Audited
    @POST
    @Path("/{id}/fees/{feeChargeId}/held-decision")
    @RolesAllowed(Roles.ADMIN)
    public CaseDetail decideHeldFees(@PathParam("id") UUID id, @PathParam("feeChargeId") UUID feeChargeId,
                                     @Valid @NotNull HeldFeesDecisionRequest request) {
        return service.decideHeldFees(id, feeChargeId, request.toNotary(), request.reason());
    }
}
