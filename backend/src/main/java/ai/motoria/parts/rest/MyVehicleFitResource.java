package ai.motoria.parts.rest;

import ai.motoria.parts.dto.FitViews;
import ai.motoria.parts.service.VehicleFitService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * «Accesorios para su carro» for a car of the buyer's own «Mi Garaje» (add-accesorios-compatibles). Another person's
 * car answers 404, like one that does not exist. The answer never carries the plate nor the car id.
 */
@Path("/me/parts/for-vehicle")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class MyVehicleFitResource {

    @Inject
    VehicleFitService fitService;

    @GET
    @Path("/{carId}")
    public FitViews.ForVehicle forGarageCar(@PathParam("carId") UUID carId,
                                            @QueryParam("drivetrain") String drivetrain,
                                            @QueryParam("bodyType") String bodyType,
                                            @QueryParam("section") String section,
                                            @QueryParam("page") @DefaultValue("0") int page,
                                            @QueryParam("size") @DefaultValue("8") int size) {
        return fitService.forGarageCar(carId, drivetrain, bodyType, new VehicleFitService.Paging(section, page, size));
    }
}
