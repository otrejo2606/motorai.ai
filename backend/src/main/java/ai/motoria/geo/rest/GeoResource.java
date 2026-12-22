package ai.motoria.geo.rest;

import ai.motoria.geo.dto.GeoViews;
import ai.motoria.geo.service.GeoPlaceService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.CacheControl;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Public reference data of add-ubicacion-cercania: cantons and districts of Costa Rica with approximate reference
 * points, and the nearest place to a point. The point of {@code /geo/nearest} is rounded to about 1 km, it is neither
 * stored nor logged; no IP geolocation is ever used.
 */
@Path("/geo")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
public class GeoResource {

    @Inject
    GeoPlaceService placeService;

    @GET
    @Path("/places")
    public Response places() {
        CacheControl cache = new CacheControl();
        cache.setMaxAge(86400);
        return Response.ok(placeService.places()).cacheControl(cache).build();
    }

    @GET
    @Path("/nearest")
    public GeoViews.PlaceView nearest(@QueryParam("lat") Double latitude, @QueryParam("lng") Double longitude) {
        return placeService.nearest(latitude, longitude);
    }
}
