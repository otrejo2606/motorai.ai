package ai.motoria.garage.rest;

import ai.motoria.common.security.CurrentUser;
import ai.motoria.garage.dto.GarageRequests;
import ai.motoria.garage.dto.GarageViews;
import ai.motoria.garage.service.GarageService;
import io.quarkus.security.Authenticated;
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
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * «Mi Garaje» of the signed-in person (add-mi-garaje). Another person's car answers 404. The insurance contact from a
 * car uses {@code POST /me/coverage/insurance-contact} with origin MI_GARAJE.
 */
@Path("/me/garage")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class MyGarageResource {

    @Inject
    CurrentUser currentUser;

    @Inject
    GarageService service;

    @GET
    public GarageViews.Garage mine() {
        return service.mine(currentUser.id());
    }

    /** Deletes every car, its reports and reminders, and the permission for reminders. */
    @DELETE
    public Response deleteAll() {
        service.deleteAll(currentUser.id());
        return Response.noContent().build();
    }

    @POST
    @Path("/cars")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(@Valid @NotNull GarageRequests.SaveCar request) {
        return Response.status(Response.Status.CREATED).entity(service.create(currentUser.id(), request)).build();
    }

    @PUT
    @Path("/cars/{carId}")
    @Consumes(MediaType.APPLICATION_JSON)
    public GarageViews.Car update(@PathParam("carId") UUID carId, @Valid @NotNull GarageRequests.SaveCar request) {
        return service.update(currentUser.id(), carId, request);
    }

    @DELETE
    @Path("/cars/{carId}")
    public Response delete(@PathParam("carId") UUID carId) {
        service.delete(currentUser.id(), carId);
        return Response.noContent().build();
    }

    @PUT
    @Path("/cars/{carId}/insurance")
    @Consumes(MediaType.APPLICATION_JSON)
    public GarageViews.Car saveInsurance(@PathParam("carId") UUID carId,
                                         @Valid @NotNull GarageRequests.SaveInsurance request) {
        return service.saveInsurance(currentUser.id(), carId, request);
    }

    @DELETE
    @Path("/cars/{carId}/insurance")
    public GarageViews.Car clearInsurance(@PathParam("carId") UUID carId) {
        return service.clearInsurance(currentUser.id(), carId);
    }

    @DELETE
    @Path("/cars/{carId}/reports/{reportId}")
    public GarageViews.Car removeReport(@PathParam("carId") UUID carId, @PathParam("reportId") UUID reportId) {
        return service.removeReport(currentUser.id(), carId, reportId);
    }

    /** «Guardar en Mi Garaje» from «Mis verificaciones» (a delivered order of the person). */
    @POST
    @Path("/verifications/{orderId}")
    @Consumes(MediaType.WILDCARD)
    public GarageViews.Car saveVerification(@PathParam("orderId") UUID orderId) {
        return service.saveVerification(currentUser.id(), orderId);
    }

    @PUT
    @Path("/reminder-consent")
    @Consumes(MediaType.APPLICATION_JSON)
    public GarageViews.Consent changeConsent(@Valid @NotNull GarageRequests.ReminderConsentChange request) {
        return service.changeConsent(currentUser.id(), request);
    }
}
