package ai.motoria.listing.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Live counts of the public search (GET /listings/facets, add-busqueda-dinamica design D2). Each group is counted with
 * every filter except its own, so a multi-select keeps showing the counts of the other options.
 * <ul>
 *     <li>{@code total}: published listings that match every filter (the "Ver 1 234 vehiculos" button);</li>
 *     <li>{@code brands}: every brand with published listings, most published first, with the count under the other
 *     filters (0 is possible); the value is the brand as published, the one to send back in {@code brand};</li>
 *     <li>{@code models}: models of the chosen brands, grouped by brand; {@code value} is {@code brand:model}, the one
 *     to send back in {@code model};</li>
 *     <li>catalog groups (province, fuel...): only values with at least one listing; the portal shows the rest with 0;</li>
 *     <li>{@code flags}: listings that would match when each one-tap filter is added to the others;</li>
 *     <li>{@code prices}: minimum and maximum price per currency, without the price filter; {@code year},
 *     {@code mileage} and {@code displacement}: minimum and maximum without their own range;</li>
 *     <li>{@code certificationLevels} (add-inspeccion-ia-certificacion): one entry per certification level, always
 *     all three, with the listings that have a valid certificate of at least that level under the other filters.</li>
 *     <li>{@code makes}, {@code catalogModels}, {@code versions} (add-catalogo-vehiculos): dependent lists of the
 *     catalog. Every active make appears, with 0 when it has no listing; the models of the chosen makes and the
 *     versions of the chosen models likewise. Each list is counted without make, model and version filters
 *     (versions: without the version filter).</li>
 * </ul>
 */
public record ListingFacetsResponse(
        long total,
        List<FacetCount> brands,
        List<ModelFacetCount> models,
        List<FacetCount> provinces,
        List<FacetCount> fuels,
        List<FacetCount> transmissions,
        List<FacetCount> drivetrains,
        List<FacetCount> bodyTypes,
        List<FacetCount> usages,
        List<FacetCount> cargoBodyTypes,
        List<FacetCount> exteriorColors,
        List<FacetCount> conditions,
        List<FacetCount> plateLastDigits,
        FlagCounts flags,
        List<PriceStats> prices,
        RangeStats year,
        RangeStats mileage,
        RangeStats displacement,
        List<FacetCount> certificationLevels,
        List<CatalogFacetCount> makes,
        List<CatalogFacetCount> catalogModels,
        List<CatalogFacetCount> versions) {

    public record FacetCount(String value, long count) {
    }

    /**
     * Count of a catalog make, model or version (add-catalogo-vehiculos, design D6). {@code code} is the value to send
     * back in {@code make}, {@code modelCode} or {@code version}; {@code parentCode} is the make of a model and the
     * model of a version; {@code inCatalog} is false for a text of published listings that is not in the catalog (a
     * pending name), which still filters through its slug.
     */
    public record CatalogFacetCount(String code, String name, String parentCode, Integer yearFrom, Integer yearTo,
                                    boolean inCatalog, long count) {
    }

    public record ModelFacetCount(String brand, String model, String value, long count) {
    }

    public record FlagCounts(
            long taxPaid,
            long inspectionCurrent,
            long singleOwner,
            long acceptsTradeIn,
            long negotiable,
            long certified,
            long notarialTransfer) {
    }

    public record PriceStats(String currency, BigDecimal min, BigDecimal max, long count) {
    }

    public record RangeStats(Integer min, Integer max) {
    }
}
