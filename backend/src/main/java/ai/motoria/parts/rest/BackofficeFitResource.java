package ai.motoria.parts.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.parts.dto.FitRequests;
import ai.motoria.parts.dto.FitViews;
import ai.motoria.parts.service.FitAdminService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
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
 * Backoffice of «Accesorios para su carro» (add-accesorios-compatibles): wheel data per catalog model and years, and
 * the kits curated by Motoria. The kit discount is ADMIN only (checked by the service).
 */
@Path("/backoffice/parts-fit")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficeFitResource {

    @Inject
    FitAdminService adminService;

    @GET
    @Path("/wheel-specs")
    public List<FitViews.WheelSpec> wheelSpecs() {
        return adminService.wheelSpecs();
    }

    @Audited
    @POST
    @Path("/wheel-specs")
    @Consumes(MediaType.APPLICATION_JSON)
    public FitViews.WheelSpec createWheelSpec(@Valid @NotNull FitRequests.SaveWheelSpec request) {
        return adminService.createWheelSpec(request);
    }

    @Audited
    @PUT
    @Path("/wheel-specs/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    public FitViews.WheelSpec updateWheelSpec(@PathParam("id") UUID id,
                                              @Valid @NotNull FitRequests.SaveWheelSpec request) {
        return adminService.updateWheelSpec(id, request);
    }

    @Audited
    @DELETE
    @Path("/wheel-specs/{id}")
    public void deleteWheelSpec(@PathParam("id") UUID id) {
        adminService.deleteWheelSpec(id);
    }

    @GET
    @Path("/kits")
    public List<FitViews.KitAdmin> kits() {
        return adminService.kits();
    }

    @Audited
    @POST
    @Path("/kits")
    @Consumes(MediaType.APPLICATION_JSON)
    public FitViews.KitAdmin createKit(@Valid @NotNull FitRequests.SaveKit request) {
        return adminService.createKit(request);
    }

    @Audited
    @PUT
    @Path("/kits/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    public FitViews.KitAdmin updateKit(@PathParam("id") UUID id, @Valid @NotNull FitRequests.SaveKit request) {
        return adminService.updateKit(id, request);
    }

    @Audited
    @DELETE
    @Path("/kits/{id}")
    public void deleteKit(@PathParam("id") UUID id) {
        adminService.deleteKit(id);
    }
}
