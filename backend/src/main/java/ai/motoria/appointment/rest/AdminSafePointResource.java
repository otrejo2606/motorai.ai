package ai.motoria.appointment.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.appointment.dto.SafePointRequest;
import ai.motoria.appointment.dto.SafePointResponse;
import ai.motoria.appointment.service.SafePointService;
import ai.motoria.common.security.Roles;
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
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * Safe point catalog in the backoffice (design D2): BACKOFFICE and ADMIN read it; only ADMIN creates and edits.
 */
@Path("/admin/safe-points")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AdminSafePointResource {

    @Inject
    SafePointService safePointService;

    @GET
    @RolesAllowed({Roles.BACKOFFICE, Roles.ADMIN})
    public List<SafePointResponse> listAll() {
        return safePointService.listAll();
    }

    @Audited
    @POST
    @RolesAllowed(Roles.ADMIN)
    public SafePointResponse create(@Valid @NotNull SafePointRequest request) {
        return safePointService.create(request);
    }

    @Audited
    @PUT
    @Path("/{safePointId}")
    @RolesAllowed(Roles.ADMIN)
    public SafePointResponse update(@PathParam("safePointId") UUID safePointId,
                                    @Valid @NotNull SafePointRequest request) {
        return safePointService.update(safePointId, request);
    }
}
