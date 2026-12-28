package ai.motoria.inspection.rest;

import ai.motoria.inspection.dto.TiveViews;
import ai.motoria.inspection.service.TiveCardService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/** add-lectura-tive-dekra: the workshop sees the TIVE card of the vehicle during the inspection (read only). */
@Path("/inspections/{inspectionId}/tive")
@Produces(MediaType.APPLICATION_JSON)
public class InspectionTiveResource {

    @Inject
    TiveCardService tiveCardService;

    @GET
    @RolesAllowed({"PARTNER", "SELLER", "DEALER", "BACKOFFICE", "ADMIN"})
    public TiveViews.ListingTive get(@PathParam("inspectionId") UUID inspectionId) {
        return tiveCardService.forInspection(inspectionId);
    }
}
