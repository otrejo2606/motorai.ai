package ai.motoria.carservice.rest;

import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.service.CatalogQueryService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Public side of «Servicios para su carro» (add-servicios-carro). A garage car ({@code garageCarId}) is only resolved
 * for its signed-in owner; for anyone else it is «not found».
 */
@Path("/services")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
public class CarServiceResource {

    @Inject
    CatalogQueryService catalog;

    @GET
    public ServiceViews.Listing list(@QueryParam("category") ServiceCategory category,
                                     @QueryParam("garageCarId") UUID garageCarId,
                                     @QueryParam("listingId") UUID listingId,
                                     @QueryParam("size") VehicleSize size,
                                     @QueryParam("near") String near) {
        return catalog.list(category, new ServiceRequests.VehicleRef(garageCarId, listingId, size), near);
    }

    @GET
    @Path("/info")
    public ServiceViews.Info info() {
        return catalog.info();
    }

    @GET
    @Path("/vehicle")
    public ServiceViews.Vehicle vehicle(@QueryParam("garageCarId") UUID garageCarId,
                                        @QueryParam("listingId") UUID listingId,
                                        @QueryParam("size") VehicleSize size) {
        return catalog.vehicle(new ServiceRequests.VehicleRef(garageCarId, listingId, size));
    }

    @GET
    @Path("/packs")
    public List<ServiceViews.Pack> packs(@QueryParam("garageCarId") UUID garageCarId,
                                         @QueryParam("listingId") UUID listingId,
                                         @QueryParam("size") VehicleSize size) {
        return catalog.packs(new ServiceRequests.VehicleRef(garageCarId, listingId, size));
    }

    @GET
    @Path("/packs/{kitId}")
    public ServiceViews.Pack pack(@PathParam("kitId") UUID kitId, @QueryParam("garageCarId") UUID garageCarId,
                                  @QueryParam("listingId") UUID listingId, @QueryParam("size") VehicleSize size) {
        return catalog.packOne(kitId, new ServiceRequests.VehicleRef(garageCarId, listingId, size));
    }

    @GET
    @Path("/installations")
    public List<ServiceViews.Installation> installations(@QueryParam("offerId") UUID offerId,
                                                         @QueryParam("garageCarId") UUID garageCarId,
                                                         @QueryParam("size") VehicleSize size) {
        return offerId == null ? List.of()
                : catalog.installations(offerId, new ServiceRequests.VehicleRef(garageCarId, null, size));
    }

    @GET
    @Path("/for-listing/{listingId}")
    public ServiceViews.Suggestions forListing(@PathParam("listingId") UUID listingId) {
        return catalog.forListing(listingId);
    }

    @GET
    @Path("/{id}")
    public ServiceViews.ServiceCard detail(@PathParam("id") UUID id, @QueryParam("garageCarId") UUID garageCarId,
                                           @QueryParam("listingId") UUID listingId,
                                           @QueryParam("size") VehicleSize size, @QueryParam("near") String near) {
        return catalog.detail(id, new ServiceRequests.VehicleRef(garageCarId, listingId, size), near);
    }

    @GET
    @Path("/{id}/availability")
    public ServiceViews.Availability availability(@PathParam("id") UUID id, @QueryParam("date") LocalDate date) {
        return catalog.availability(id, date == null ? LocalDate.now(java.time.ZoneId.of("America/Costa_Rica")) : date);
    }
}
