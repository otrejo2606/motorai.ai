package ai.motoria.listing.rest;

import ai.motoria.listing.dto.SavedSearchViews.CreateSavedSearch;
import ai.motoria.listing.dto.SavedSearchViews.SavedSearchItem;
import ai.motoria.listing.dto.SavedSearchViews.UpdateSavedSearch;
import ai.motoria.listing.service.SavedSearchService;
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

import java.util.List;
import java.util.UUID;

/** Search alerts of the signed-in person (add-captacion-mercado D4). */
@Path("/me/saved-searches")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class SavedSearchResource {

    @Inject
    SavedSearchService savedSearchService;

    @GET
    public List<SavedSearchItem> list() {
        return savedSearchService.list();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public SavedSearchItem create(@Valid @NotNull CreateSavedSearch request) {
        return savedSearchService.create(request);
    }

    @PUT
    @Path("/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    public SavedSearchItem update(@PathParam("id") UUID id, @Valid @NotNull UpdateSavedSearch request) {
        return savedSearchService.update(id, request);
    }

    @DELETE
    @Path("/{id}")
    public void delete(@PathParam("id") UUID id) {
        savedSearchService.delete(id);
    }
}
