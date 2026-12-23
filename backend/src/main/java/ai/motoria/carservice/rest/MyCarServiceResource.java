package ai.motoria.carservice.rest;

import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.DefaultValue;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.service.BookingService;
import ai.motoria.carservice.service.PurchaseService;
import ai.motoria.carservice.service.QuoteService;
import ai.motoria.common.security.DailyQuota;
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
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * The customer's side (add-servicios-carro): book and pay a service, buy a mixed pack or a product with its
 * installation, «Mis servicios», cancel and rate; quote requests with photos, compare and accept one. Every id is
 * checked against the signed-in customer (another person's booking or request is «not found»).
 */
@Path("/me/services")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class MyCarServiceResource {

    @Inject
    BookingService bookingService;

    @Inject
    PurchaseService purchaseService;

    @Inject
    QuoteService quoteService;

    @POST
    @Path("/bookings")
    @Consumes(MediaType.APPLICATION_JSON)
    @DailyQuota(value = "service-bookings", defaultLimit = 20)
    public ServiceViews.Booking book(@Valid @NotNull ServiceRequests.Book request) {
        return bookingService.book(request);
    }

    @POST
    @Path("/purchases")
    @Consumes(MediaType.APPLICATION_JSON)
    @DailyQuota(value = "service-bookings", defaultLimit = 20)
    public ServiceViews.Purchase purchase(@Valid @NotNull ServiceRequests.Purchase request) {
        return purchaseService.purchase(request);
    }

    /**
     * «Mis servicios», newest first. The body is still the array of bookings; {@code page} (from 0) and {@code size}
     * (at most 100) page it and the {@value #TOTAL_HEADER} header says how many there are in all (audit finding 20).
     */
    @GET
    @Path("/bookings")
    public Response bookings(@QueryParam("page") @DefaultValue("0") int page,
                             @QueryParam("size") @DefaultValue("100") int size) {
        PageResponse<ServiceViews.Booking> result = bookingService.mine(page, size);
        return Response.ok(result.items()).header(TOTAL_HEADER, result.total()).build();
    }

    static final String TOTAL_HEADER = "X-Total-Count";

    @GET
    @Path("/bookings/{id}")
    public ServiceViews.Booking booking(@PathParam("id") UUID id) {
        return bookingService.mineOne(id);
    }

    @POST
    @Path("/bookings/{id}/cancel")
    @Consumes(MediaType.APPLICATION_JSON)
    public ServiceViews.Booking cancel(@PathParam("id") UUID id, @Valid ServiceRequests.Cancel request) {
        return bookingService.cancelMine(id, request == null ? null : request.reason());
    }

    @POST
    @Path("/bookings/{id}/rate")
    @Consumes(MediaType.APPLICATION_JSON)
    public ServiceViews.Booking rate(@PathParam("id") UUID id, @Valid @NotNull ServiceRequests.Rate request) {
        return bookingService.rate(id, request.rating(), request.comment());
    }

    /** Quote requests cost partners' time: a daily quota per customer besides the limit of open requests. */
    @POST
    @Path("/quotes")
    @Consumes(MediaType.APPLICATION_JSON)
    @DailyQuota(value = "service-quote-requests", defaultLimit = 5)
    public ServiceViews.QuoteRequest requestQuote(@Valid @NotNull ServiceRequests.CreateQuote request) {
        return quoteService.create(request);
    }

    /** As {@link #bookings}: the array, paged with {@code page} and {@code size} (50 by default, at most 100). */
    @GET
    @Path("/quotes")
    public Response quotes(@QueryParam("page") @DefaultValue("0") int page,
                           @QueryParam("size") @DefaultValue("50") int size) {
        PageResponse<ServiceViews.QuoteRequest> result = quoteService.mine(page, size);
        return Response.ok(result.items()).header(TOTAL_HEADER, result.total()).build();
    }

    @GET
    @Path("/quotes/{id}")
    public ServiceViews.QuoteRequest quote(@PathParam("id") UUID id) {
        return quoteService.mineOne(id);
    }

    @POST
    @Path("/quotes/{id}/cancel")
    public ServiceViews.QuoteRequest cancelQuote(@PathParam("id") UUID id) {
        return quoteService.cancel(id);
    }

    @POST
    @Path("/quotes/{id}/accept")
    @Consumes(MediaType.APPLICATION_JSON)
    public ServiceViews.Booking accept(@PathParam("id") UUID id, @Valid @NotNull ServiceRequests.AcceptQuote request) {
        return quoteService.accept(id, request);
    }

    /** «Cotizar este arreglo»: the damages of the customer's own AI inspection (empty for anyone else's). */
    @GET
    @Path("/inspection-damages/{inspectionId}")
    public List<ServiceViews.Damage> inspectionDamages(@PathParam("inspectionId") UUID inspectionId) {
        return quoteService.inspectionDamages(inspectionId);
    }
}
