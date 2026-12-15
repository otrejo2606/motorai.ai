package ai.motoria.listing.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.listing.dto.ListingSummaryResponse;
import ai.motoria.listing.service.FavoriteService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/** Saved listings of the signed-in person (add-captacion-mercado D3). */
@Path("/me/favorites")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class FavoriteResource {

    @Inject
    FavoriteService favoriteService;

    @GET
    public PageResponse<ListingSummaryResponse> list(@QueryParam("page") @DefaultValue("0") int page,
                                                     @QueryParam("size") @DefaultValue("20") int size) {
        return favoriteService.list(page, size);
    }

    @GET
    @Path("/ids")
    public List<UUID> ids() {
        return favoriteService.ids();
    }

    @PUT
    @Path("/{listingId}")
    public void add(@PathParam("listingId") UUID listingId) {
        favoriteService.add(listingId);
    }

    @DELETE
    @Path("/{listingId}")
    public void remove(@PathParam("listingId") UUID listingId) {
        favoriteService.remove(listingId);
    }
}
