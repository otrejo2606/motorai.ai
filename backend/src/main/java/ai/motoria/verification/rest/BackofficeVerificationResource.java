package ai.motoria.verification.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.verification.domain.VerificationStatus;
import ai.motoria.verification.dto.VerificationRequests;
import ai.motoria.verification.dto.VerificationViews;
import ai.motoria.verification.service.VerificationOrderService;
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
 * Backoffice tray of the verification orders (add-orden-verificacion, design D6). Only the ADMIN gives a payment back.
 */
@Path("/backoffice/verification-orders")
@RolesAllowed({"BACKOFFICE", "ADMIN"})
@Produces(MediaType.APPLICATION_JSON)
public class BackofficeVerificationResource {

    @Inject
    VerificationOrderService service;

    @Inject
    CurrentUser currentUser;

    /** Without a status: every paid order not yet delivered (PAID, IN_PROGRESS, WAITING_OWNER). */
    @GET
    public PageResponse<VerificationViews.BackofficeOrder> list(@QueryParam("status") VerificationStatus status,
                                                               @QueryParam("page") @DefaultValue("0") int page,
                                                               @QueryParam("size") @DefaultValue("20") int size) {
        return service.list(status, page, size);
    }

    @GET
    @Path("/{orderId}")
    public VerificationViews.BackofficeOrder get(@PathParam("orderId") UUID orderId) {
        return service.get(orderId);
    }

    @Audited
    @POST
    @Path("/{orderId}/start")
    public VerificationViews.BackofficeOrder start(@PathParam("orderId") UUID orderId) {
        return service.start(orderId, AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/{orderId}/registry-check")
    public VerificationViews.BackofficeOrder checkRegistry(@PathParam("orderId") UUID orderId) {
        return service.checkRegistry(orderId, currentUser.id());
    }

    @Audited
    @PUT
    @Path("/{orderId}/partner")
    @Consumes(MediaType.APPLICATION_JSON)
    public VerificationViews.BackofficeOrder assignPartner(@PathParam("orderId") UUID orderId,
                                                           @Valid @NotNull VerificationRequests.AssignPartner request) {
        return service.assignPartner(orderId, request.partnerId());
    }

    @Audited
    @POST
    @Path("/{orderId}/waiting-owner")
    public VerificationViews.BackofficeOrder waitForOwner(@PathParam("orderId") UUID orderId) {
        return service.waitForOwner(orderId);
    }

    @Audited
    @POST
    @Path("/{orderId}/owner-ready")
    public VerificationViews.BackofficeOrder ownerReady(@PathParam("orderId") UUID orderId) {
        return service.ownerReady(orderId);
    }

    @Audited
    @PUT
    @Path("/{orderId}/inspection")
    @Consumes(MediaType.APPLICATION_JSON)
    public VerificationViews.BackofficeOrder linkInspection(@PathParam("orderId") UUID orderId,
                                                            @Valid @NotNull VerificationRequests.LinkInspection request) {
        return service.linkInspection(orderId, request.inspectionId());
    }

    @Audited
    @PUT
    @Path("/{orderId}/results")
    @Consumes(MediaType.APPLICATION_JSON)
    public VerificationViews.BackofficeOrder saveResults(@PathParam("orderId") UUID orderId,
                                                         @Valid @NotNull VerificationRequests.SaveResults request) {
        return service.saveResults(orderId, request);
    }

    @Audited
    @POST
    @Path("/{orderId}/deliver")
    public VerificationViews.BackofficeOrder deliver(@PathParam("orderId") UUID orderId) {
        return service.deliver(orderId);
    }

    @Audited
    @POST
    @Path("/{orderId}/refund")
    @RolesAllowed("ADMIN")
    @Consumes(MediaType.APPLICATION_JSON)
    public VerificationViews.BackofficeOrder refund(@PathParam("orderId") UUID orderId,
                                                    @Valid @NotNull VerificationRequests.Refund request) {
        return service.refund(orderId, request.reason());
    }
}
