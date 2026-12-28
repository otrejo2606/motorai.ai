package ai.motoria.highend.rest;

import ai.motoria.common.security.CurrentUser;
import ai.motoria.highend.dto.HighEndRequests;
import ai.motoria.highend.dto.HighEndViews;
import ai.motoria.highend.service.HighEndListingService;
import jakarta.annotation.security.RolesAllowed;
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

import java.util.UUID;

/**
 * The seller's premium options and collection mark of one of their listings (add-gama-alta-coleccion): «Precio a
 * consultar», «Solo compradores verificados», the collection data and its documents.
 */
@Path("/high-end/my-listings/{listingId}")
@RolesAllowed({"SELLER", "DEALER", "ADMIN"})
@Produces(MediaType.APPLICATION_JSON)
public class SellerHighEndResource {

    @Inject
    HighEndListingService service;

    @Inject
    CurrentUser currentUser;

    @GET
    public HighEndViews.Seller get(@PathParam("listingId") UUID listingId) {
        return service.sellerView(currentUser.id(), listingId);
    }

    @PUT
    @Path("/options")
    @Consumes(MediaType.APPLICATION_JSON)
    public HighEndViews.Seller options(@PathParam("listingId") UUID listingId,
                                       @Valid @NotNull HighEndRequests.Options request) {
        return service.changeOptions(currentUser.id(), listingId, request);
    }

    @PUT
    @Path("/collection")
    @Consumes(MediaType.APPLICATION_JSON)
    public HighEndViews.Seller collection(@PathParam("listingId") UUID listingId,
                                          @Valid @NotNull HighEndRequests.CollectionMark request) {
        return service.markCollection(currentUser.id(), listingId, request);
    }

    @POST
    @Path("/documents")
    @Consumes(MediaType.APPLICATION_JSON)
    public HighEndViews.Seller addDocument(@PathParam("listingId") UUID listingId,
                                           @Valid @NotNull HighEndRequests.AddDocument request) {
        return service.addDocument(currentUser.id(), listingId, request);
    }

    @DELETE
    @Path("/documents/{documentId}")
    public HighEndViews.Seller removeDocument(@PathParam("listingId") UUID listingId,
                                              @PathParam("documentId") UUID documentId) {
        return service.removeDocument(currentUser.id(), listingId, documentId);
    }
}
