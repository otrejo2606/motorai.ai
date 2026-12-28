package ai.motoria.geo.rest;

import ai.motoria.geo.dto.GeoViews;
import ai.motoria.geo.service.BuyerLocationService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * «Cerca de» of the signed-in buyer (add-ubicacion-cercania): canton and optional district, never coordinates.
 * {@code GET} answers 204 when nothing is saved; {@code DELETE} forgets it.
 */
@Path("/me/location")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class BuyerLocationResource {

    @Inject
    BuyerLocationService service;

    @GET
    public Response current() {
        return service.current().map(place -> Response.ok(place).build()).orElseGet(() -> Response.noContent().build());
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public GeoViews.PlaceView save(@Valid @NotNull GeoViews.BuyerLocationRequest request) {
        return service.save(request);
    }

    @DELETE
    public void delete() {
        service.delete();
    }
}
