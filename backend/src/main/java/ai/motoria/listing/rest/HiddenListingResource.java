package ai.motoria.listing.rest;

import ai.motoria.listing.service.HiddenListingService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * «No me interesa» of the signed-in person: ids of the listings hidden from their search results, oldest first.
 * Anonymous visitors keep the list in the browser; at sign-in the portal merges it with PUT.
 */
@Path("/me/hidden-listings")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class HiddenListingResource {

    /** Browser list to merge, oldest first. */
    public record MergeRequest(@NotNull @Size(max = HiddenListingService.MAX_HIDDEN) List<UUID> listingIds) {
    }

    @Inject
    HiddenListingService hiddenListingService;

    @GET
    public List<UUID> ids() {
        return hiddenListingService.ids();
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public List<UUID> merge(@Valid @NotNull MergeRequest request) {
        return hiddenListingService.merge(request.listingIds());
    }

    @PUT
    @Path("/{listingId}")
    public void hide(@PathParam("listingId") UUID listingId) {
        hiddenListingService.hide(listingId);
    }

    @DELETE
    @Path("/{listingId}")
    public void show(@PathParam("listingId") UUID listingId) {
        hiddenListingService.show(listingId);
    }
}
