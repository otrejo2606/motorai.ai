package ai.motoria.assistedsale.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.assistedsale.domain.AssistedSaleStatus;
import ai.motoria.assistedsale.dto.AssistedSaleRequests;
import ai.motoria.assistedsale.dto.AssistedSaleViews;
import ai.motoria.assistedsale.service.AssistedSaleService;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.persistence.AuditSubject;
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

/**
 * «Ventas asistidas» in the backoffice (add-plan-maestro-comercial D6): requests, accepting the service, attributed
 * buyers, the confirmed closing (which computes and charges the commission) and cancelling with a reason. Closing and
 * charging are ADMIN only: they move money.
 */
@Path("/backoffice/assisted-sales")
@RolesAllowed({"BACKOFFICE", "ADMIN"})
@Produces(MediaType.APPLICATION_JSON)
public class BackofficeAssistedSaleResource {

    @Inject
    AssistedSaleService service;

    @GET
    public PageResponse<AssistedSaleViews.Sale> list(@QueryParam("status") AssistedSaleStatus status,
                                                     @QueryParam("page") @DefaultValue("0") int page,
                                                     @QueryParam("size") @DefaultValue("20") int size) {
        return service.list(status, page, size);
    }

    @GET
    @Path("/{saleId}")
    public AssistedSaleViews.Sale get(@PathParam("saleId") UUID saleId) {
        return service.get(saleId);
    }

    @Audited
    @POST
    @Path("/{saleId}/accept")
    public AssistedSaleViews.Sale accept(@PathParam("saleId") UUID saleId) {
        return service.accept(saleId, AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/{saleId}/leads")
    @Consumes(MediaType.APPLICATION_JSON)
    public AssistedSaleViews.Sale addLead(@PathParam("saleId") UUID saleId,
                                          @Valid @NotNull AssistedSaleRequests.AddLead request) {
        return service.addLead(saleId, request);
    }

    @Audited
    @POST
    @Path("/{saleId}/close")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public AssistedSaleViews.Sale close(@PathParam("saleId") UUID saleId,
                                        @Valid @NotNull AssistedSaleRequests.Close request) {
        return service.close(saleId, request, AuditSubject.current());
    }

    @Audited
    @POST
    @Path("/{saleId}/charge")
    @RolesAllowed("ADMIN")
    public AssistedSaleViews.Sale retryCharge(@PathParam("saleId") UUID saleId) {
        return service.retryCharge(saleId);
    }

    @Audited
    @POST
    @Path("/{saleId}/cancel")
    @Consumes(MediaType.APPLICATION_JSON)
    public AssistedSaleViews.Sale cancel(@PathParam("saleId") UUID saleId,
                                         @Valid @NotNull AssistedSaleRequests.Cancel request) {
        return service.cancel(saleId, request.reason(), AuditSubject.current());
    }
}
