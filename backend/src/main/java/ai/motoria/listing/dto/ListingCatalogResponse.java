package ai.motoria.listing.dto;

/**
 * Catalog codes of a listing (add-catalogo-vehiculos, design D4). Public: the codes of the catalog are public data. A
 * level is null when it did not match; the names come from the public catalog endpoints, the listing keeps the brand
 * and model text of the registry.
 */
public record ListingCatalogResponse(String makeCode, String modelCode, String versionCode) {
}
