package ai.motoria.verification.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.verification.dto.VerificationRequests;
import ai.motoria.verification.dto.VerificationViews;
import ai.motoria.verification.service.VerificationOrderService;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * «Verificar otro carro» for the person who asks (add-orden-verificacion). Prices are public; ordering, the list
 * «Mis verificaciones» and the report require a session. Another person's order answers 404.
 */
@Path("/verification-orders")
@Produces(MediaType.APPLICATION_JSON)
public class VerificationOrderResource {

    @Inject
    VerificationOrderService service;

    @Inject
    CurrentUser currentUser;

    @GET
    @Path("/offers")
    @PermitAll
    public VerificationViews.Offers offers() {
        return service.offers();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public Response create(@Valid @NotNull VerificationRequests.CreateOrder request) {
        return Response.status(Response.Status.CREATED).entity(service.create(currentUser.id(), request)).build();
    }

    @GET
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public PageResponse<VerificationViews.Order> mine(@QueryParam("page") @DefaultValue("0") int page,
                                                     @QueryParam("size") @DefaultValue("20") int size) {
        return service.listMine(currentUser.id(), page, size);
    }

    @GET
    @Path("/{orderId}")
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public VerificationViews.Order get(@PathParam("orderId") UUID orderId) {
        return service.getMine(currentUser.id(), orderId);
    }

    @POST
    @Path("/{orderId}/cancel")
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public VerificationViews.Order cancel(@PathParam("orderId") UUID orderId) {
        return service.cancelMine(currentUser.id(), orderId);
    }

    @GET
    @Path("/{orderId}/report")
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public VerificationViews.Report report(@PathParam("orderId") UUID orderId) {
        return service.reportForRequester(currentUser.id(), orderId);
    }

    /** New share link (the previous one stops working). The token is returned once. */
    @POST
    @Path("/{orderId}/share-link")
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public Response share(@PathParam("orderId") UUID orderId) {
        return Response.ok(service.share(currentUser.id(), orderId)).header("Cache-Control", "no-store").build();
    }

    @DELETE
    @Path("/{orderId}/share-link")
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public VerificationViews.Order revokeShare(@PathParam("orderId") UUID orderId) {
        return service.revokeShare(currentUser.id(), orderId);
    }
}
