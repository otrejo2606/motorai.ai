package ai.motoria.common.port;

import java.util.Collection;
import java.util.List;

/**
 * Implemented by {@code catalog} (add-catalogo-vehiculos, design D4). The listing module never reads the catalog
 * schema: it asks this port to match the text of the registry or of the seller to canonical codes, to check a choice
 * of the seller and to name the codes of the search facets. A name that does not match never blocks anything: it is
 * left as a pending name for the ADMIN and the listing keeps its text.
 */
public interface CatalogPort {

    /**
     * Codes for the make, model and version texts (registry or seller). Every name that does not match is recorded as
     * pending with the listing as its usage; the VIN, when present, suggests the make through its WMI. Each level is
     * null when it does not match; a level is only matched when its parent matched.
     */
    CatalogMatch match(CatalogMatchRequest request);

    /**
     * Checks a choice of the seller: the make, model and version exist, are active and belong to each other, and the
     * version covers {@code modelYear}. Codes may be null from a level down (no model, or no version).
     *
     * @throws ai.motoria.common.exception.InvalidRequestException CATALOG_SELECTION_INVALID when they do not
     */
    CatalogMatch checkSelection(String makeCode, String modelCode, String versionCode, Integer modelYear);

    /** Names of the given codes of any level (make, model or version); unknown codes are left out. */
    List<CatalogEntry> describe(Collection<String> codes);

    /** Active makes, ordered by name (search facets, which show every make even with 0 listings). */
    List<CatalogEntry> activeMakes();

    /** Active models of these makes, ordered by name. */
    List<CatalogEntry> activeModels(Collection<String> makeCodes);

    /** Active versions of these models, ordered by year and name. */
    List<CatalogEntry> activeVersions(Collection<String> modelCodes);
}
