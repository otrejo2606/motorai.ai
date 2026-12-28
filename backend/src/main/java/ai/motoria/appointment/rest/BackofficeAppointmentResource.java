package ai.motoria.appointment.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.appointment.domain.AppointmentStatus;
import ai.motoria.appointment.dto.AppointmentResponse;
import ai.motoria.appointment.dto.AvailableSlotsResponse;
import ai.motoria.appointment.dto.CancelAppointmentRequest;
import ai.motoria.appointment.dto.ProposeRescheduleRequest;
import ai.motoria.appointment.service.AppointmentBackofficeService;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.security.Roles;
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
 * Appointment tray of the backoffice (design D4). The operator is the existing BACKOFFICE role (and ADMIN): no new
 * Keycloak role; the owner may later restrict it to an APPOINTMENT_OPERATOR role (gate in tasks.md).
 */
@Path("/backoffice/appointments")
@RolesAllowed({Roles.BACKOFFICE, Roles.ADMIN})
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class BackofficeAppointmentResource {

    @Inject
    AppointmentBackofficeService backofficeService;

    /**
     * @param status empty lists the active ones (requested, reschedule proposed, confirmed)
     */
    @GET
    public PageResponse<AppointmentResponse> list(@QueryParam("status") AppointmentStatus status,
                                                  @QueryParam("page") @DefaultValue("0") int page,
                                                  @QueryParam("size") @DefaultValue("20") int size) {
        return backofficeService.list(status, page, size);
    }

    @GET
    @Path("/{appointmentId}/alternatives")
    public AvailableSlotsResponse alternatives(@PathParam("appointmentId") UUID appointmentId) {
        return backofficeService.alternatives(appointmentId);
    }

    @Audited
    @POST
    @Path("/{appointmentId}/confirm")
    public AppointmentResponse confirm(@PathParam("appointmentId") UUID appointmentId) {
        return backofficeService.confirm(appointmentId);
    }

    @Audited
    @POST
    @Path("/{appointmentId}/propose")
    public AppointmentResponse propose(@PathParam("appointmentId") UUID appointmentId,
                                       @Valid @NotNull ProposeRescheduleRequest request) {
        return backofficeService.proposeReschedule(appointmentId, request.startsAt());
    }

    @Audited
    @POST
    @Path("/{appointmentId}/cancel")
    public AppointmentResponse cancel(@PathParam("appointmentId") UUID appointmentId,
                                      @Valid @NotNull CancelAppointmentRequest request) {
        return backofficeService.cancel(appointmentId, request.reason());
    }

    @Audited
    @POST
    @Path("/{appointmentId}/complete")
    public AppointmentResponse complete(@PathParam("appointmentId") UUID appointmentId) {
        return backofficeService.complete(appointmentId);
    }

    @Audited
    @POST
    @Path("/{appointmentId}/no-show")
    public AppointmentResponse noShow(@PathParam("appointmentId") UUID appointmentId) {
        return backofficeService.markNoShow(appointmentId);
    }
}
