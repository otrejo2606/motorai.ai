package ai.motoria.common.port;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Criteria of a market read (add-comparador-precio, design D2): comparables of the fair price, alternatives of the
 * listing detail and candidates of the buyer assistant. Null or empty means "no condition". Prices are compared only in
 * {@code currency}: there is no exchange rate in the project (add-busqueda-dinamica, design D5).
 *
 * @param brand               compared without case; null for any
 * @param model               compared without case; null for any
 * @param publishedWithinDays only listings published in the last days (database clock); null for any date
 * @param includeSold         also SOLD listings (with their last published price), read apart and appended
 * @param limit               most rows per status (PUBLISHED and, when included, SOLD)
 * @param catalogModelCode    catalog model (add-catalogo-vehiculos, design D7): listings with that code, plus listings
 *                            without a code whose brand and model text match; null to compare the text only
 */
public record MarketQuery(
        String countryCode,
        String currency,
        UUID excludeId,
        String brand,
        String model,
        String category,
        List<String> bodyTypes,
        List<String> fuels,
        List<String> transmissions,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        Integer yearFrom,
        Integer yearTo,
        Integer minMileage,
        Integer maxMileage,
        Integer publishedWithinDays,
        boolean includeSold,
        int limit,
        String catalogModelCode) {

    public MarketQuery {
        bodyTypes = bodyTypes == null ? List.of() : List.copyOf(bodyTypes);
        fuels = fuels == null ? List.of() : List.copyOf(fuels);
        transmissions = transmissions == null ? List.of() : List.copyOf(transmissions);
        catalogModelCode = catalogModelCode == null || catalogModelCode.isBlank() ? null : catalogModelCode;
    }

    /** Without a catalog model: brand and model compared as text only (as before add-catalogo-vehiculos). */
    public MarketQuery(String countryCode, String currency, UUID excludeId, String brand, String model,
                       String category, List<String> bodyTypes, List<String> fuels, List<String> transmissions,
                       BigDecimal minPrice, BigDecimal maxPrice, Integer yearFrom, Integer yearTo, Integer minMileage,
                       Integer maxMileage, Integer publishedWithinDays, boolean includeSold, int limit) {
        this(countryCode, currency, excludeId, brand, model, category, bodyTypes, fuels, transmissions, minPrice,
                maxPrice, yearFrom, yearTo, minMileage, maxMileage, publishedWithinDays, includeSold, limit, null);
    }
}
