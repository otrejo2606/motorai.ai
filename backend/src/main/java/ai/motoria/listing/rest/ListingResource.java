package ai.motoria.listing.rest;

import ai.motoria.common.security.DailyQuota;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.listing.dto.AttachPhotoRequest;
import ai.motoria.listing.dto.CopySuggestionResponse;
import ai.motoria.listing.dto.DeclaredVehicleRequest;
import ai.motoria.listing.dto.ListingCatalogRequest;
import ai.motoria.listing.dto.CreateListingRequest;
import ai.motoria.listing.dto.ListingFacetsResponse;
import ai.motoria.listing.dto.ListingLifecycleViews;
import ai.motoria.listing.dto.ListingImportViews;
import ai.motoria.listing.dto.ListingStatsResponse;
import ai.motoria.listing.service.ListingStatsService;
import ai.motoria.listing.service.ListingImportService;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.security.ClientAddress;
import ai.motoria.listing.service.ListingAvailabilityService;
import ai.motoria.listing.service.ListingViewCounter;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.core.Context;
import ai.motoria.listing.dto.ListingResponse;
import ai.motoria.listing.dto.ListingSearchRequest;
import ai.motoria.listing.dto.ListingSummaryResponse;
import ai.motoria.listing.dto.ListingTransferTermsRequest;
import ai.motoria.listing.dto.UpdateListingRequest;
import ai.motoria.listing.service.ListingCatalogService;
import ai.motoria.listing.service.ListingContactService;
import ai.motoria.listing.domain.ContactChannel;
import ai.motoria.listing.dto.ContactWhatsappRequest;
import ai.motoria.listing.dto.MileageExplanationRequest;
import ai.motoria.listing.service.ListingCopyAssistService;
import ai.motoria.listing.service.ListingPhotoService;
import ai.motoria.listing.service.ListingSearchService;
import ai.motoria.listing.service.ListingService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.BeanParam;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@Path("/listings")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ListingResource {

    @Inject
    ListingService listingService;

    @Inject
    ListingAvailabilityService listingAvailabilityService;

    @Inject
    ListingViewCounter listingViewCounter;

    @Inject
    ListingStatsService listingStatsService;

    @Inject
    ListingImportService listingImportService;

    @Inject
    ListingSearchService listingSearchService;

    @Inject
    ListingPhotoService listingPhotoService;

    @Inject
    ListingCopyAssistService listingCopyAssistService;

    @Inject
    ListingCatalogService listingCatalogService;

    @Inject
    ListingContactService listingContactService;

    @POST
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public Response create(@Valid CreateListingRequest request) {
        ListingResponse response = listingService.create(request);
        return Response.created(URI.create("/listings/" + response.id()))
                .entity(response)
                .build();
    }

    @GET
    @PermitAll
    public PageResponse<ListingSummaryResponse> search(@BeanParam ListingSearchRequest request) {
        return listingSearchService.search(request);
    }

    /**
     * Featured strip of add-promocion-redes: published listings with a paid placement now, random order, at most 12.
     */
    @GET
    @Path("/featured")
    @PermitAll
    public List<ListingSummaryResponse> featured(@QueryParam("limit") @DefaultValue("8") int limit) {
        return listingSearchService.featured(limit);
    }

    /**
     * Live counts of the public search with the same filters (add-busqueda-dinamica, design D2).
     */
    @GET
    @Path("/facets")
    @PermitAll
    public ListingFacetsResponse facets(@BeanParam ListingSearchRequest request) {
        return listingSearchService.facets(request);
    }

    @GET
    @Path("/{listingId}")
    @PermitAll
    public ListingResponse getById(@PathParam("listingId") UUID listingId, @Context HttpServerRequest httpRequest) {
        ListingResponse listing = listingService.getById(listingId);
        // Public views only: the owner and the backoffice see sellerId, so they are not counted (add-captacion-mercado D3).
        if (listing.sellerId() == null && listing.status() == ListingStatus.PUBLISHED && httpRequest != null) {
            listingViewCounter.record(listingId, ClientAddress.resolve(httpRequest), httpRequest.getHeader("User-Agent"));
        }
        return listing;
    }

    /**
     * «Escribir al vendedor» (add-plan-maestro-comercial D2): redirects to the seller's WhatsApp with the name and code
     * of the listing; the number is never in the public page. Counts the exit click (rate limited like every endpoint).
     */
    @GET
    @Path("/{listingId}/whatsapp")
    @Authenticated
    public Response sellerWhatsapp(@PathParam("listingId") UUID listingId, @Context HttpServerRequest httpRequest,
                                   @Context HttpHeaders headers) {
        // Signed-in buyers only, with a daily limit per user: the number must not be harvested anonymously.
        String url = listingContactService.sellerWhatsappUrl(listingId,
                httpRequest == null ? null : ClientAddress.resolve(httpRequest),
                httpRequest == null ? null : httpRequest.getHeader("User-Agent"));
        boolean json = headers != null && headers.getAcceptableMediaTypes().stream()
                .anyMatch(type -> type.isCompatible(MediaType.APPLICATION_JSON_TYPE) && !type.isWildcardType());
        Response.ResponseBuilder response = json
                ? Response.ok(java.util.Map.of("url", url), MediaType.APPLICATION_JSON_TYPE)
                : Response.status(Response.Status.FOUND).location(URI.create(url));
        return response.header("Cache-Control", "no-store").header("Referrer-Policy", "no-referrer").build();
    }

    /** «Pedir verificación» (D3): the portal opens Motoria's WhatsApp and reports the exit click here. */
    @POST
    @Path("/{listingId}/verify-click")
    @Consumes(MediaType.WILDCARD)
    @PermitAll
    public Response verifyClick(@PathParam("listingId") UUID listingId, @Context HttpServerRequest httpRequest) {
        listingContactService.record(listingId, ContactChannel.VERIFY,
                httpRequest == null ? null : ClientAddress.resolve(httpRequest),
                httpRequest == null ? null : httpRequest.getHeader("User-Agent"));
        return Response.noContent().build();
    }

    /** The WhatsApp buyers of this listing write to; null or blank stops it (D2). */
    @PUT
    @Path("/{listingId}/contact-whatsapp")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse updateContactWhatsapp(@PathParam("listingId") UUID listingId,
                                                 @Valid @NotNull ContactWhatsappRequest request) {
        listingContactService.updateContactWhatsapp(listingId, request.whatsapp());
        return listingService.getById(listingId);
    }

    /**
     * Kilometraje por verificar: the seller explains why the declared mileage differs from the technical review card
     * or the history. Only the analyst reads the text; it never closes the inconsistency by itself.
     */
    @PUT
    @Path("/{listingId}/mileage-explanation")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse explainMileage(@PathParam("listingId") UUID listingId,
                                          @Valid @NotNull MileageExplanationRequest request) {
        listingContactService.explainMileage(listingId, request.explanation());
        return listingService.getById(listingId);
    }

    @PUT
    @Path("/{listingId}")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse update(@PathParam("listingId") UUID listingId, @Valid UpdateListingRequest request) {
        return listingService.update(listingId, request);
    }

    /**
     * «Incluir la compraventa y el traspaso con el notario aliado de Motoria» and who pays it (add-citas-y-compraventa).
     */
    @PUT
    @Path("/{listingId}/notarial-transfer")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse updateTransferTerms(@PathParam("listingId") UUID listingId,
                                               @Valid @NotNull ListingTransferTermsRequest request) {
        return listingService.updateTransferTerms(listingId, request);
    }

    /**
     * Make, model and version picked from the catalog in the sell portal, or the text of a level that is not in the
     * lists (add-catalogo-vehiculos, design D4). Never required to publish.
     */
    /**
     * Brand, model, year and fuel declared by the seller (add-publicacion-pagada). The registry, queried once the
     * publication is paid, confirms or replaces them.
     */
    @PUT
    @Path("/{listingId}/declared-vehicle")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse declareVehicle(@PathParam("listingId") UUID listingId,
                                          @Valid @NotNull DeclaredVehicleRequest request) {
        return listingService.declareVehicle(listingId, request);
    }

    @PUT
    @Path("/{listingId}/catalog")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse updateCatalog(@PathParam("listingId") UUID listingId,
                                         @Valid @NotNull ListingCatalogRequest request) {
        return listingCatalogService.choose(listingId, request);
    }

    @PUT
    @Path("/{listingId}/photos/{slot}")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse attachPhoto(@PathParam("listingId") UUID listingId,
                                       @PathParam("slot") String slot,
                                       @Valid AttachPhotoRequest request) {
        return listingPhotoService.attach(listingId, slot, request.mediaId());
    }

    @DELETE
    @Path("/{listingId}/photos/{slot}")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse removePhoto(@PathParam("listingId") UUID listingId, @PathParam("slot") String slot) {
        return listingPhotoService.remove(listingId, slot);
    }

    @POST
    @DailyQuota(value = "listing-copy-suggestions", defaultLimit = 20)
    @Path("/{listingId}/copy-suggestions")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public CopySuggestionResponse copySuggestions(@PathParam("listingId") UUID listingId,
                                                  @QueryParam("language") @DefaultValue("es") String language) {
        return listingCopyAssistService.suggest(listingId, language);
    }

    @PATCH
    @Path("/{listingId}/submit-review")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse submitForReview(@PathParam("listingId") UUID listingId) {
        return listingService.submitForReview(listingId);
    }

    @PATCH
    @Path("/{listingId}/publish")
    @RolesAllowed({"BACKOFFICE", "ADMIN"})
    public ListingResponse publish(@PathParam("listingId") UUID listingId) {
        return listingService.publish(listingId);
    }

    @PATCH
    @Path("/{listingId}/return-to-seller")
    @RolesAllowed({"BACKOFFICE", "ADMIN"})
    public ListingResponse returnToSeller(@PathParam("listingId") UUID listingId,
                                          @Valid ListingLifecycleViews.ReturnToSellerRequest request) {
        return listingService.returnToSeller(listingId, request.reason());
    }

    @PATCH
    @Path("/{listingId}/mark-sold")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse markSold(@PathParam("listingId") UUID listingId) {
        return listingService.markSold(listingId);
    }

    @PATCH
    @Path("/{listingId}/request-certification")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse requestCertification(@PathParam("listingId") UUID listingId) {
        return listingService.requestCertification(listingId);
    }

    // ---------- add-captacion-mercado D1/D3 ----------

    @POST
    @Path("/{listingId}/availability/confirm")
    @Consumes(MediaType.WILDCARD)
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse confirmAvailability(@PathParam("listingId") UUID listingId) {
        return listingAvailabilityService.confirm(listingId);
    }

    @POST
    @Path("/{listingId}/reactivate")
    @Consumes(MediaType.WILDCARD)
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse reactivate(@PathParam("listingId") UUID listingId) {
        return listingAvailabilityService.reactivate(listingId);
    }

    @POST
    @Path("/{listingId}/sold")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse sold(@PathParam("listingId") UUID listingId, ListingLifecycleViews.SoldRequest request) {
        return listingAvailabilityService.markSold(listingId, request == null ? null : request.soldVia());
    }

    @POST
    @Path("/{listingId}/sold")
    @Consumes(MediaType.WILDCARD)
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse soldWithoutBody(@PathParam("listingId") UUID listingId) {
        return listingAvailabilityService.markSold(listingId, null);
    }

    @PUT
    @Path("/{listingId}/price")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingResponse changePrice(@PathParam("listingId") UUID listingId,
                                       @Valid @NotNull ListingLifecycleViews.PriceRequest request) {
        return listingAvailabilityService.changePrice(listingId, request.price());
    }

    @GET
    @Path("/{listingId}/stats")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingStatsResponse stats(@PathParam("listingId") UUID listingId) {
        return listingStatsService.stats(listingId);
    }

    /** Reads a pasted listing into a suggestion; nothing is stored and links are never opened (D6). */
    @POST
    @Path("/import/parse")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public ListingImportViews.ParsedListing parseImport(@Valid @NotNull ListingImportViews.ParseRequest request) {
        return listingImportService.parseText(request.text());
    }
}
