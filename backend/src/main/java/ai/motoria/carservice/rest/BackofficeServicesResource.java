package ai.motoria.carservice.rest;

import ai.motoria.carservice.domain.BookingStatus;
import ai.motoria.carservice.domain.QuoteRequestStatus;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.service.BookingService;
import ai.motoria.carservice.service.QuoteService;
import ai.motoria.carservice.service.ServiceAdminService;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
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
import java.util.UUID;

/**
 * Backoffice of «Servicios para su carro» (add-servicios-carro): bookings, quote requests and services for the
 * BACKOFFICE; the parameters (commissions, quote deadline, seller discount, informative tint text) only for ADMIN.
 * The partners are approved in /admin/partners and the mixed packs are kits of /backoffice/parts.
 */
@Path("/backoffice/services")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficeServicesResource {

    @Inject
    BookingService bookingService;

    @Inject
    QuoteService quoteService;

    @Inject
    ServiceAdminService adminService;

    @GET
    @Path("/bookings")
    public PageResponse<ServiceViews.Booking> bookings(@QueryParam("status") BookingStatus status,
                                                       @QueryParam("page") @DefaultValue("0") int page,
                                                       @QueryParam("size") @DefaultValue("50") int size) {
        return bookingService.search(status, page, size);
    }

    @GET
    @Path("/quotes")
    public PageResponse<ServiceViews.QuoteRequest> quotes(@QueryParam("status") QuoteRequestStatus status,
                                                          @QueryParam("page") @DefaultValue("0") int page,
                                                          @QueryParam("size") @DefaultValue("50") int size) {
        return quoteService.search(status, page, size);
    }

    @GET
    @Path("/catalog")
    public List<ServiceViews.ServiceCard> services() {
        return adminService.services();
    }

    @Audited
    @POST
    @Path("/catalog/{id}/pause")
    public ServiceViews.ServiceCard pause(@PathParam("id") UUID id) {
        return adminService.setActive(id, false);
    }

    @Audited
    @POST
    @Path("/catalog/{id}/activate")
    public ServiceViews.ServiceCard activate(@PathParam("id") UUID id) {
        return adminService.setActive(id, true);
    }

    @GET
    @Path("/settings")
    public ServiceViews.Settings settings() {
        return adminService.settings();
    }

    @Audited
    @PUT
    @Path("/settings")
    @RolesAllowed("ADMIN")
    @Consumes(MediaType.APPLICATION_JSON)
    public ServiceViews.Settings updateSettings(@Valid @NotNull ServiceRequests.SaveSettings request) {
        return adminService.updateSettings(request);
    }
}
