package ai.motoria.vehiclereport.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.vehiclereport.dto.VehicleReportViews;
import ai.motoria.vehiclereport.service.VehicleReportService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * «Informe Motoria» of any vehicle for the backoffice (add-informe-vehiculo): complete VIN, plate and the text of the
 * registry annotations, so every read is audited.
 */
@Path("/backoffice/vehicle-reports")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficeVehicleReportResource {

    @Inject
    VehicleReportService service;

    @GET
    @Path("/vehicles/{vehicleId}")
    @Audited
    public Response ofVehicle(@PathParam("vehicleId") UUID vehicleId) {
        VehicleReportViews.Report report = service.forVehicle(vehicleId);
        return Response.ok(report).header("Cache-Control", "no-store").build();
    }
}
