package ai.motoria.coverage.rest;

import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.service.CoverageSettings;
import ai.motoria.coverage.service.CoverageCatalogService;
import ai.motoria.coverage.service.IncludedWarrantyService;
import ai.motoria.coverage.service.ListingWarrantyService;
import ai.motoria.coverage.service.PartnerRequestService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Public side of add-respaldo-aliados: whether partners are signed (home text), the optional warranty and what it
 * covers (D12), the insurance broker (D13), the partners of each product (the consent names them) and the warranty seal
 * of a listing (only for a warranty in force).
 */
@Path("/coverage")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
public class CoverageResource {

    private static final int MAX_IDS = 60;

    @Inject
    CoverageSettings settings;

    @Inject
    PartnerRequestService requestService;

    @Inject
    IncludedWarrantyService includedWarrantyService;

    @Inject
    ListingWarrantyService listingWarrantyService;

    @Inject
    CoverageCatalogService catalogService;

    @Inject
    ai.motoria.coverage.service.InsuranceQuoteService quoteService;

    @GET
    @Path("/public/settings")
    public CoverageViews.PublicSettings settings() {
        return new CoverageViews.PublicSettings(settings.partnersLive(), settings.consentVersion(),
                includedWarrantyService.offer(), catalogService.warranty(), catalogService.broker(),
                quoteService.publicSettings());
    }

    @GET
    @Path("/partners")
    public List<CoverageViews.PartnerOption> partners(@QueryParam("product") @NotNull CoverageProduct product) {
        return requestService.partnerOptions(product);
    }

    @GET
    @Path("/listings/{listingId}/warranty")
    public CoverageViews.PublicListingWarranty listing(@PathParam("listingId") UUID listingId) {
        return listingWarrantyService.forListing(listingId);
    }

    /** Listing cards: which of these listings (comma separated ids, at most 60) have a warranty in force. */
    @GET
    @Path("/listings/warranty")
    public List<UUID> listings(@QueryParam("ids") String ids) {
        List<UUID> parsed = new ArrayList<>();
        if (ids != null) {
            for (String id : ids.split(",")) {
                if (parsed.size() >= MAX_IDS) {
                    break;
                }
                try {
                    parsed.add(UUID.fromString(id.strip()));
                } catch (IllegalArgumentException ignored) {
                    // malformed ids are skipped
                }
            }
        }
        return listingWarrantyService.listingsWithWarranty(parsed);
    }
}
