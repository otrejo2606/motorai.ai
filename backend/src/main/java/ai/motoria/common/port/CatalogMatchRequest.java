package ai.motoria.common.port;

import java.util.UUID;

/**
 * Text to match against the catalog (add-catalogo-vehiculos, design D4).
 *
 * @param listingId   listing that carries the names (usage of the pending names); never null
 * @param makeText    make as the registry or the seller wrote it; null or blank when unknown
 * @param modelText   model as received; null or blank when unknown
 * @param versionText version (style of the registry); null or blank when unknown
 * @param modelYear   year of the vehicle; filters the versions and is kept with a pending version
 * @param vin         VIN of the registry; its WMI suggests the make; null when unknown
 * @param origin      REGISTRY or SELLER
 */
public record CatalogMatchRequest(
        UUID listingId,
        String makeText,
        String modelText,
        String versionText,
        Integer modelYear,
        String vin,
        String origin) {

    public static final String REGISTRY = "REGISTRY";
    public static final String SELLER = "SELLER";
}
