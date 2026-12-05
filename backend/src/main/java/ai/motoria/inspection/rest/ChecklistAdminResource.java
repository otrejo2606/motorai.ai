package ai.motoria.inspection.rest;

import ai.motoria.inspection.dto.InspectionRequests;
import ai.motoria.inspection.dto.InspectionViews;
import ai.motoria.inspection.service.ChecklistService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

/**
 * Edition of the mechanical checklist per country; ADMIN only (red-aliados "Revision fisica complementaria").
 */
@Path("/admin/inspection-checklist")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMIN")
public class ChecklistAdminResource {

    @Inject
    ChecklistService checklistService;

    @GET
    @Path("/{country}")
    public List<InspectionViews.ChecklistItem> list(@PathParam("country") String country) {
        return checklistService.list(country, true);
    }

    @PUT
    @Path("/{country}/{code}")
    public InspectionViews.ChecklistItem upsert(@PathParam("country") String country, @PathParam("code") String code,
                                                @Valid InspectionRequests.UpdateChecklistItem request) {
        return checklistService.upsert(country, code, request);
    }
}
