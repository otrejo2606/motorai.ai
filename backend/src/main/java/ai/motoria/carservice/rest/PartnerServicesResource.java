package ai.motoria.carservice.rest;

import ai.motoria.carservice.domain.PartnerQuoteStatus;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.service.BookingService;
import ai.motoria.carservice.service.PartnerServicesService;
import ai.motoria.carservice.service.QuoteService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The partner's panel of services (role PARTNER and an active operator row of the partner, checked by the services):
 * its services, its bookings and the quote requests sent to its partners only (add-servicios-carro).
 */
@Path("/partner-portal/services")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("PARTNER")
public class PartnerServicesResource {

    @Inject
    PartnerServicesService partnerServices;

    @Inject
    BookingService bookingService;

    @Inject
    QuoteService quoteService;

    @GET
    @Path("/catalog")
    public ServiceViews.PartnerCatalog catalog() {
        return partnerServices.catalog();
    }

    @POST
    @Path("/catalog")
    @Consumes(MediaType.APPLICATION_JSON)
    public ServiceViews.ServiceCard create(@Valid @NotNull ServiceRequests.SaveService request) {
        return partnerServices.create(request);
    }

    @PUT
    @Path("/catalog/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    public ServiceViews.ServiceCard update(@PathParam("id") UUID id,
                                           @Valid @NotNull ServiceRequests.SaveService request) {
        return partnerServices.update(id, request);
    }

    @POST
    @Path("/catalog/{id}/pause")
    public ServiceViews.ServiceCard pause(@PathParam("id") UUID id) {
        return partnerServices.setActive(id, false);
    }

    @POST
    @Path("/catalog/{id}/activate")
    public ServiceViews.ServiceCard activate(@PathParam("id") UUID id) {
        return partnerServices.setActive(id, true);
    }

    @GET
    @Path("/bookings")
    public List<ServiceViews.Booking> bookings(@QueryParam("from") LocalDate from) {
        return bookingService.partnerBookings(from);
    }

    @POST
    @Path("/bookings/{id}/complete")
    public ServiceViews.Booking complete(@PathParam("id") UUID id) {
        return bookingService.partnerAction(id, "complete");
    }

    @POST
    @Path("/bookings/{id}/no-show")
    public ServiceViews.Booking noShow(@PathParam("id") UUID id) {
        return bookingService.partnerAction(id, "no-show");
    }

    @GET
    @Path("/quotes")
    public List<ServiceViews.InboxItem> quotes(@QueryParam("status") PartnerQuoteStatus status) {
        return quoteService.inbox(status);
    }

    @GET
    @Path("/quotes/{quoteId}")
    public ServiceViews.InboxItem quote(@PathParam("quoteId") UUID quoteId) {
        return quoteService.inboxOne(quoteId);
    }

    @POST
    @Path("/quotes/{quoteId}/answer")
    @Consumes(MediaType.APPLICATION_JSON)
    public ServiceViews.InboxItem answer(@PathParam("quoteId") UUID quoteId,
                                         @Valid @NotNull ServiceRequests.Answer request) {
        return quoteService.answer(quoteId, request);
    }

    @POST
    @Path("/quotes/{quoteId}/decline")
    @Consumes(MediaType.APPLICATION_JSON)
    public ServiceViews.InboxItem decline(@PathParam("quoteId") UUID quoteId, @Valid ServiceRequests.Decline request) {
        return quoteService.decline(quoteId, request == null ? null : request.note());
    }
}
