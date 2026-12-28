package ai.motoria.appointment.rest;

import ai.motoria.appointment.dto.AppointmentResponse;
import ai.motoria.appointment.dto.AvailabilityRequest;
import ai.motoria.appointment.dto.AvailabilityResponse;
import ai.motoria.appointment.dto.AvailableSlotsResponse;
import ai.motoria.appointment.dto.CancelAppointmentRequest;
import ai.motoria.appointment.dto.CreateAppointmentRequest;
import ai.motoria.appointment.service.AppointmentService;
import ai.motoria.appointment.service.AvailabilityService;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.security.Roles;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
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
 * Appointments to see a vehicle (add-citas-y-compraventa): the seller's availability per listing, the free slots, the
 * buyer's request and «Mis citas». Any authenticated user can be a buyer; a party who is not in the appointment gets
 * 404. Only the free slots are public (add-disponibilidad-publica-precio-tarjeta); everything else, the request of
 * the appointment included, needs a session.
 */
@Path("/appointments")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AppointmentResource {

    @Inject
    AvailabilityService availabilityService;

    @Inject
    AppointmentService appointmentService;

    @GET
    @Path("/listings/{listingId}/availability")
    @RolesAllowed({Roles.SELLER, Roles.DEALER, Roles.ADMIN})
    public AvailabilityResponse availability(@PathParam("listingId") UUID listingId) {
        return availabilityService.get(listingId);
    }

    @PUT
    @Path("/listings/{listingId}/availability")
    @RolesAllowed({Roles.SELLER, Roles.DEALER, Roles.ADMIN})
    public AvailabilityResponse replaceAvailability(@PathParam("listingId") UUID listingId,
                                                    @Valid @NotNull AvailabilityRequest request) {
        return availabilityService.replace(listingId, request);
    }

    /**
     * Free slots of a published listing at an active safe point. Public (add-disponibilidad-publica-precio-tarjeta):
     * the listing page shows them before signing in; the answer has only times and the zone, never the seller.
     */
    @GET
    @Path("/listings/{listingId}/slots")
    @PermitAll
    public AvailableSlotsResponse slots(@PathParam("listingId") UUID listingId,
                                        @QueryParam("safePointId") @NotNull UUID safePointId) {
        return availabilityService.slots(listingId, safePointId);
    }

    @POST
    public AppointmentResponse request(@Valid @NotNull CreateAppointmentRequest request) {
        return appointmentService.request(request);
    }

    /**
     * @param as BUYER (default) or SELLER
     */
    @GET
    @Path("/mine")
    public PageResponse<AppointmentResponse> mine(@QueryParam("as") @DefaultValue("BUYER") String as,
                                                  @QueryParam("page") @DefaultValue("0") int page,
                                                  @QueryParam("size") @DefaultValue("20") int size) {
        return appointmentService.mine(as, page, size);
    }

    @GET
    @Path("/{appointmentId}")
    public AppointmentResponse get(@PathParam("appointmentId") UUID appointmentId) {
        return appointmentService.get(appointmentId);
    }

    @POST
    @Path("/{appointmentId}/cancel")
    public AppointmentResponse cancel(@PathParam("appointmentId") UUID appointmentId,
                                      @Valid CancelAppointmentRequest request) {
        return appointmentService.cancel(appointmentId, request == null ? null : request.reason());
    }

    @POST
    @Path("/{appointmentId}/accept-reschedule")
    public AppointmentResponse acceptReschedule(@PathParam("appointmentId") UUID appointmentId) {
        return appointmentService.acceptReschedule(appointmentId);
    }
}
