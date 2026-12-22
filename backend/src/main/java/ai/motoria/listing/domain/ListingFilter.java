package ai.motoria.listing.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.TreeSet;

/**
 * Validated public search filters (add-busqueda-dinamica, design D1 to D3). Built by {@code ListingSearchParser} from
 * the query string; only PUBLISHED listings are ever searched. Every list is distinct and sorted (enums by declaration
 * order), so two equal searches give equal filters: the filter is also the key of the facet cache.
 * <ul>
 *     <li>{@code brands}: brands chosen without a model (lower case): every model of the brand matches;</li>
 *     <li>{@code brandModels}: chosen models as {@code brand:model} (lower case); their brand matches only with those
 *     models;</li>
 *     <li>{@code looseModels}: models sent without a brand (former single {@code model} parameter), any brand;</li>
 *     <li>multi-value groups match any of their values (OR); {@code features} must all be declared (AND);</li>
 *     <li>boolean flags only filter when true (a buyer never asks for "marchamo not paid"); {@code notarialTransfer}
 *     (add-citas-y-compraventa) keeps the listings that include the transfer with the allied notary;</li>
 *     <li>{@code currency} is the currency of {@code minPrice} and {@code maxPrice}: the range matches listings of
 *     both currencies by their price in that currency (audit finding 5, the normalized columns of V122);</li>
 *     <li>{@code textTokens}: words of the free text, without accents and in lower case; every word must appear in
 *     the brand, the model or the title.</li>
 *     <li>{@code certification} (add-inspeccion-ia-certificacion): minimum certification level with a certificate
 *     still valid when the query runs (the database clock), null for any. It is not the registry {@code trustLevel}
 *     nor the {@code certified} flag (registry verified).</li>
 *     <li>{@code makeCodes}, {@code modelCodes}, {@code versionCodes} (add-catalogo-vehiculos, design D6): catalog
 *     codes. A make chosen through one of its models only matches with those models (as brands and brand models);
 *     a listing without catalog codes matches by the slug of its text (fallback). Makes and models belong to the
 *     BRAND and MODEL groups; versions to the VERSION group.</li>
 *     <li>{@code origin} (add-ubicacion-cercania): the buyer's point, rounded to about 1 km, for the «Más cercanos»
 *     order and, with a radius, the «A menos de N km» filter; null without a buyer location.</li>
 * </ul>
 */
public record ListingFilter(
        List<String> brands,
        List<String> brandModels,
        List<String> looseModels,
        List<Province> provinces,
        List<Fuel> fuels,
        List<Transmission> transmissions,
        List<Drivetrain> drivetrains,
        List<BodyType> bodyTypes,
        List<VehicleUsage> usages,
        List<CargoBodyType> cargoBodyTypes,
        List<VehicleColor> exteriorColors,
        List<VehicleCondition> conditions,
        List<Integer> plateLastDigits,
        List<VehicleFeature> features,
        String currency,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        Integer yearFrom,
        Integer yearTo,
        Integer minMileage,
        Integer maxMileage,
        Integer minDisplacement,
        Integer maxDisplacement,
        Integer minSeats,
        Integer minCargoCapacityKg,
        boolean taxPaid,
        boolean inspectionCurrent,
        boolean singleOwner,
        boolean acceptsTradeIn,
        boolean negotiable,
        boolean certified,
        boolean notarialTransfer,
        TrustLevel trustLevel,
        CertificationLevel certification,
        List<String> textTokens,
        List<String> makeCodes,
        List<String> modelCodes,
        List<String> versionCodes,
        List<ListingCategory> categories,
        boolean premium,
        SellerKind sellerKind,
        VehicleStock stock,
        SearchOrigin origin) {

    /** Separator of a brand and a model in {@code brandModels} and in the {@code model} query parameter. */
    public static final String MODEL_SEPARATOR = ":";

    public ListingFilter {
        brands = List.copyOf(brands);
        brandModels = List.copyOf(brandModels);
        looseModels = List.copyOf(looseModels);
        provinces = List.copyOf(provinces);
        fuels = List.copyOf(fuels);
        transmissions = List.copyOf(transmissions);
        drivetrains = List.copyOf(drivetrains);
        bodyTypes = List.copyOf(bodyTypes);
        usages = List.copyOf(usages);
        cargoBodyTypes = List.copyOf(cargoBodyTypes);
        exteriorColors = List.copyOf(exteriorColors);
        conditions = List.copyOf(conditions);
        plateLastDigits = List.copyOf(plateLastDigits);
        features = List.copyOf(features);
        textTokens = List.copyOf(textTokens);
        makeCodes = List.copyOf(makeCodes);
        modelCodes = List.copyOf(modelCodes);
        versionCodes = List.copyOf(versionCodes);
        categories = categories == null ? List.of() : List.copyOf(categories);
    }

    /** Without a buyer location (add-ubicacion-cercania): the former shape of the filter. */
    public ListingFilter(List<String> brands, List<String> brandModels, List<String> looseModels,
                         List<Province> provinces, List<Fuel> fuels, List<Transmission> transmissions,
                         List<Drivetrain> drivetrains, List<BodyType> bodyTypes, List<VehicleUsage> usages,
                         List<CargoBodyType> cargoBodyTypes, List<VehicleColor> exteriorColors,
                         List<VehicleCondition> conditions, List<Integer> plateLastDigits, List<VehicleFeature> features,
                         String currency, BigDecimal minPrice, BigDecimal maxPrice, Integer yearFrom, Integer yearTo,
                         Integer minMileage, Integer maxMileage, Integer minDisplacement, Integer maxDisplacement,
                         Integer minSeats, Integer minCargoCapacityKg, boolean taxPaid, boolean inspectionCurrent,
                         boolean singleOwner, boolean acceptsTradeIn, boolean negotiable, boolean certified,
                         boolean notarialTransfer, TrustLevel trustLevel, CertificationLevel certification,
                         List<String> textTokens, List<String> makeCodes, List<String> modelCodes,
                         List<String> versionCodes, List<ListingCategory> categories, boolean premium,
                         SellerKind sellerKind, VehicleStock stock) {
        this(brands, brandModels, looseModels, provinces, fuels, transmissions, drivetrains, bodyTypes, usages,
                cargoBodyTypes, exteriorColors, conditions, plateLastDigits, features, currency, minPrice, maxPrice,
                yearFrom, yearTo, minMileage, maxMileage, minDisplacement, maxDisplacement, minSeats,
                minCargoCapacityKg, taxPaid, inspectionCurrent, singleOwner, acceptsTradeIn, negotiable, certified,
                notarialTransfer, trustLevel, certification, textTokens, makeCodes, modelCodes, versionCodes,
                categories, premium, sellerKind, stock, null);
    }

    /** The same filter with the buyer's point (add-ubicacion-cercania); null removes it. */
    public ListingFilter withOrigin(SearchOrigin newOrigin) {
        return new ListingFilter(brands, brandModels, looseModels, provinces, fuels, transmissions, drivetrains,
                bodyTypes, usages, cargoBodyTypes, exteriorColors, conditions, plateLastDigits, features, currency,
                minPrice, maxPrice, yearFrom, yearTo, minMileage, maxMileage, minDisplacement, maxDisplacement,
                minSeats, minCargoCapacityKg, taxPaid, inspectionCurrent, singleOwner, acceptsTradeIn, negotiable,
                certified, notarialTransfer, trustLevel, certification, textTokens, makeCodes, modelCodes,
                versionCodes, categories, premium, sellerKind, stock, newOrigin);
    }

    /** No filter at all: every published listing. */
    public static ListingFilter none() {
        return new ListingFilter(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, null, null, null, null,
                null, null, null, null, null, false, false, false, false, false, false, false, null, null, List.of(),
                List.of(), List.of(), List.of(), List.of(), false, null, null);
    }

    /**
     * Makes chosen alone or through one of their catalog models (sorted): the makes of the catalog model facet
     * (add-catalogo-vehiculos, design D6). The make of a model code is the part before its first dot.
     */
    public List<String> selectedMakeCodes() {
        TreeSet<String> all = new TreeSet<>(makeCodes);
        for (String model : modelCodes) {
            int dot = model.indexOf('.');
            if (dot > 0) {
                all.add(model.substring(0, dot));
            }
        }
        return List.copyOf(all);
    }

    public boolean hasCatalogMakeOrModel() {
        return !makeCodes.isEmpty() || !modelCodes.isEmpty();
    }

    /** Brands chosen alone or through one of their models (lower case, sorted): the brands of the model facet. */
    public List<String> selectedBrands() {
        TreeSet<String> all = new TreeSet<>(brands);
        for (String pair : brandModels) {
            int separator = pair.indexOf(MODEL_SEPARATOR);
            if (separator > 0) {
                all.add(pair.substring(0, separator));
            }
        }
        return List.copyOf(all);
    }

    public boolean hasBrandOrModel() {
        return !brands.isEmpty() || !brandModels.isEmpty() || !looseModels.isEmpty();
    }

    public boolean hasPriceRange() {
        return minPrice != null || maxPrice != null;
    }
}
