package ai.motoria.listing.service;

import ai.motoria.common.port.CatalogMatch;
import ai.motoria.common.port.CatalogMatchRequest;
import ai.motoria.common.port.CatalogPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.dto.ListingCatalogRequest;
import ai.motoria.listing.dto.ListingResponse;
import ai.motoria.listing.exception.ListingInvalidStateException;
import ai.motoria.listing.mapper.ListingMapper;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.UUID;

/**
 * Catalog codes of a listing (add-catalogo-vehiculos, design D4) through the {@link CatalogPort}; the listing module
 * never reads the catalog schema. The registry text (Credid) is the official source: when it matches a model, its
 * codes replace the choice of the seller. When it does not, the choice of the seller stays. The seller may also pick
 * the codes in the sell portal or leave a text that becomes a pending name. Nothing here ever blocks the save or the
 * publication of a listing: a failure of the catalog is logged and the listing keeps its text.
 */
@ApplicationScoped
public class ListingCatalogService {

    @Inject
    CatalogPort catalogPort;

    @Inject
    ListingAccess listingAccess;

    @Inject
    ListingMapper listingMapper;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    ListingVehicleViews listingVehicleViews;

    /**
     * Matches the registry text of the listing (brand, model and year already copied from the vehicle; the style and
     * the VIN read from it). Does nothing when the listing has no brand yet (the registry was not consulted).
     */
    public void applyRegistry(Listing listing, VehicleSnapshot vehicle) {
        if (listing.getBrand() == null || listing.getBrand().isBlank()) {
            return;
        }
        try {
            CatalogMatch match = catalogPort.match(registryRequest(listing, vehicle));
            apply(listing, merge(listing, match));
        } catch (RuntimeException exception) {
            Log.warnv("Catalog match skipped | listing={0} error={1}", listing.getId(),
                    exception.getClass().getSimpleName());
        }
    }

    /**
     * Codes after a registry match: a matched model replaces what the listing had, keeping the version of the seller
     * when it belongs to that model and the registry did not give one; without a matched model the listing keeps its
     * codes when the registry make is the same (or was not matched), and only the registry make when it differs.
     */
    static CatalogMatch merge(Listing listing, CatalogMatch match) {
        if (match.modelCode() != null) {
            String version = match.versionCode();
            String sellerVersion = listing.getCatalogVersionCode();
            if (version == null && sellerVersion != null && match.modelCode().equals(listing.getCatalogModelCode())) {
                version = sellerVersion;
            }
            return new CatalogMatch(match.makeCode(), match.modelCode(), version);
        }
        if (match.makeCode() != null && !match.makeCode().equals(listing.getCatalogMakeCode())) {
            // The registry is the official source of the make: a choice of the seller under another make is dropped,
            // so a listing can never be searched or priced as a vehicle of another make.
            return new CatalogMatch(match.makeCode(), null, null);
        }
        return new CatalogMatch(listing.getCatalogMakeCode(), listing.getCatalogModelCode(),
                listing.getCatalogVersionCode());
    }

    static CatalogMatchRequest registryRequest(Listing listing, VehicleSnapshot vehicle) {
        String style = vehicle == null ? null : vehicle.attribute("STYLE").orElse(null);
        String vin = vehicle == null ? null : vehicle.attribute("VIN").orElse(null);
        return new CatalogMatchRequest(listing.getId(), listing.getBrand(), listing.getModel(), style,
                listing.getModelYear(), vin, CatalogMatchRequest.REGISTRY);
    }

    /**
     * Choice of the seller in the sell portal (PUT /listings/{id}/catalog). The codes are checked against the active
     * catalog (HTTP 400 CATALOG_SELECTION_INVALID); a level left without a code but with a text is matched as the seller
     * wrote it, and recorded as pending when it is not in the catalog.
     */
    @Transactional
    public ListingResponse choose(UUID listingId, ListingCatalogRequest request) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        if (!listing.isEditable()) {
            throw new ListingInvalidStateException("Only DRAFT listings can change their catalog codes");
        }
        CatalogMatch selection = catalogPort.checkSelection(request.makeCode(), request.modelCode(),
                request.versionCode(), listing.getModelYear());
        CatalogMatch result = withSellerText(listing, selection, request);
        apply(listing, result);
        VehicleSnapshot vehicle = listingVehicleViews.forOwnerView(listing).orElse(null);
        return listingMapper.toResponse(listing, vehicle, true);
    }

    private CatalogMatch withSellerText(Listing listing, CatalogMatch selection, ListingCatalogRequest request) {
        String makeText = blankToNull(request.makeText());
        String modelText = blankToNull(request.modelText());
        String versionText = blankToNull(request.versionText());
        if (selection.makeCode() == null) {
            if (makeText == null) {
                return selection;
            }
            return catalogPort.match(sellerRequest(listing, makeText, modelText, versionText));
        }
        if (selection.modelCode() == null) {
            if (modelText == null) {
                return selection;
            }
            // A code is its own slug, so the make code as text matches the same make.
            return catalogPort.match(sellerRequest(listing, selection.makeCode(), modelText, versionText));
        }
        if (selection.versionCode() == null && versionText != null) {
            String modelPart = selection.modelCode().substring(selection.modelCode().indexOf('.') + 1);
            return catalogPort.match(sellerRequest(listing, selection.makeCode(), modelPart, versionText));
        }
        return selection;
    }

    private static CatalogMatchRequest sellerRequest(Listing listing, String make, String model, String version) {
        return new CatalogMatchRequest(listing.getId(), make, model, version, listing.getModelYear(), null,
                CatalogMatchRequest.SELLER);
    }

    private static void apply(Listing listing, CatalogMatch match) {
        listing.applyCatalogCodes(match.makeCode(), match.modelCode(), match.versionCode());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
