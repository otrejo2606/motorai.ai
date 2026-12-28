package ai.motoria.garage.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.garage.dto.GarageRequests;
import ai.motoria.garage.dto.GarageViews;
import ai.motoria.garage.repository.GarageCarRepository;
import ai.motoria.garage.service.GarageBackofficeService;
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
 * «Mi Garaje» in the backoffice (add-mi-garaje): counts and list (read only) and marking a policy as VERIFIED.
 */
@Path("/backoffice/garage")
@RolesAllowed({"BACKOFFICE", "ADMIN"})
@Produces(MediaType.APPLICATION_JSON)
public class BackofficeGarageResource {

    @Inject
    GarageBackofficeService service;

    @GET
    @Path("/summary")
    public GarageViews.Summary summary() {
        return service.summary();
    }

    @GET
    @Path("/cars")
    public PageResponse<GarageViews.BackofficeCar> list(@QueryParam("filter") GarageCarRepository.Filter filter,
                                                        @QueryParam("page") @DefaultValue("0") int page,
                                                        @QueryParam("size") @DefaultValue("20") int size) {
        return service.list(filter, page, size);
    }

    @Audited
    @POST
    @Path("/cars/{carId}/insurance/verify")
    @Consumes(MediaType.APPLICATION_JSON)
    public GarageViews.BackofficeCar verifyInsurance(@PathParam("carId") UUID carId,
                                                     @Valid @NotNull GarageRequests.VerifyInsurance request) {
        return service.verifyInsurance(carId, request, AuditSubject.current());
    }
}
