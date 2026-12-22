package ai.motoria.assistedsale.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.assistedsale.dto.AssistedSaleRequests;
import ai.motoria.assistedsale.dto.AssistedSaleViews;
import ai.motoria.assistedsale.service.AssistedSaleService;
import ai.motoria.common.security.CurrentUser;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.UUID;

/**
 * Assisted sale for the seller (add-plan-maestro-comercial D6): the dated terms (public, the calculator uses them),
 * asking for the service from a listing, its status and cancelling it before the closing.
 */
@Path("/assisted-sales")
@Produces(MediaType.APPLICATION_JSON)
public class AssistedSaleResource {

    @Inject
    AssistedSaleService service;

    @Inject
    CurrentUser currentUser;

    @GET
    @Path("/terms")
    @PermitAll
    public AssistedSaleViews.Terms terms() {
        return service.terms();
    }

    @GET
    @Path("/mine")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public List<AssistedSaleViews.Sale> mine() {
        return service.mine(currentUser.id());
    }

    @Audited
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public Response request(@Valid @NotNull AssistedSaleRequests.Create request) {
        return Response.status(Response.Status.CREATED).entity(service.request(currentUser.id(), request)).build();
    }

    @Audited
    @POST
    @Path("/{saleId}/cancel")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public AssistedSaleViews.Sale cancel(@PathParam("saleId") UUID saleId,
                                         @Valid @NotNull AssistedSaleRequests.Cancel request) {
        return service.cancelMine(currentUser.id(), saleId, request.reason());
    }
}
