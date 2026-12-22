package ai.motoria.listing.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.listing.dto.ListingSummaryResponse;
import ai.motoria.listing.service.ListingShowcaseService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.Map;

/**
 * Public showcase of «Gama alta y colección» (add-gama-alta-coleccion): {@code segment} HIGH_END or COLLECTION and an
 * optional quick {@code type}. Prices of «Precio a consultar» listings come empty, as in the search.
 */
@Path("/showcase")
@PermitAll
@Produces(MediaType.APPLICATION_JSON)
public class ListingShowcaseResource {

    @Inject
    ListingShowcaseService service;

    @GET
    @Path("/listings")
    public PageResponse<ListingSummaryResponse> listings(
            @QueryParam("segment") @DefaultValue("HIGH_END") ListingShowcaseService.Segment segment,
            @QueryParam("type") ListingShowcaseService.ShowcaseType type,
            @QueryParam("page") @DefaultValue("0") int page,
            @QueryParam("size") @DefaultValue("12") int size) {
        return service.page(segment, type, page, size);
    }

    @GET
    @Path("/counts")
    public Map<ListingShowcaseService.ShowcaseType, Long> counts(
            @QueryParam("segment") @DefaultValue("HIGH_END") ListingShowcaseService.Segment segment) {
        return service.counts(segment);
    }
}
