package ai.motoria.vehiclereport.rest;

import ai.motoria.common.security.DailyQuota;
import ai.motoria.vehiclereport.dto.VehicleReportViews;
import ai.motoria.vehiclereport.service.VehicleReportService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * «Informe Motoria» of a vehicle (add-informe-vehiculo). The report of a published listing is public like the listing
 * itself; the one of a verification order and the one of a garage car need a session and only exist for their owner
 * (anything else answers 404). A report may trigger one call to the NHTSA for a VIN not seen before, so each reader has
 * a daily quota. Private reports are never cached.
 */
@Path("/vehicle-reports")
@Produces(MediaType.APPLICATION_JSON)
public class VehicleReportResource {

    @Inject
    VehicleReportService service;

    @GET
    @Path("/listings/{listingId}")
    @PermitAll
    @DailyQuota(value = "vehicle-reports", defaultLimit = 120)
    public Response ofListing(@PathParam("listingId") UUID listingId) {
        return noStore(service.forListing(listingId));
    }

    /** Only the «kilometraje saludable» of a listing: the chip next to the mileage in the listing page. */
    @GET
    @Path("/listings/{listingId}/healthy-mileage")
    @PermitAll
    public VehicleReportViews.HealthyMileageView healthyMileage(@PathParam("listingId") UUID listingId) {
        return service.healthyMileageForListing(listingId);
    }

    @GET
    @Path("/verification-orders/{orderId}")
    @Authenticated
    @DailyQuota(value = "vehicle-reports", defaultLimit = 120)
    public Response ofVerification(@PathParam("orderId") UUID orderId) {
        return noStore(service.forVerification(orderId));
    }

    @GET
    @Path("/garage-cars/{carId}")
    @Authenticated
    @DailyQuota(value = "vehicle-reports", defaultLimit = 120)
    public Response ofGarageCar(@PathParam("carId") UUID carId) {
        return noStore(service.forGarageCar(carId));
    }

    private static Response noStore(VehicleReportViews.Report report) {
        return Response.ok(report).header("Cache-Control", "no-store").build();
    }
}
