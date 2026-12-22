package ai.motoria.listing.service;

import ai.motoria.common.domain.GeoPoint;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.domain.BodyType;
import ai.motoria.listing.domain.CargoBodyType;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.Drivetrain;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.ListingSort;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.SearchOrigin;
import ai.motoria.listing.domain.Transmission;
import ai.motoria.listing.domain.TrustLevel;
import ai.motoria.listing.domain.VehicleColor;
import ai.motoria.listing.domain.SellerKind;
import ai.motoria.listing.domain.VehicleCondition;
import ai.motoria.listing.domain.VehicleStock;
import ai.motoria.listing.domain.VehicleFeature;
import ai.motoria.listing.domain.VehicleUsage;
import ai.motoria.listing.dto.ListingSearchRequest;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.repository.ListingSearchSql;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Turns the query string of the public search into a {@link ListingFilter} (add-busqueda-dinamica, design D1). Rules:
 * <ul>
 *     <li>blank values are ignored; repeated values count once;</li>
 *     <li>an unknown catalog value gives {@code LISTING_SEARCH_VALUE_UNKNOWN} with {@code parameter=value} as detail;</li>
 *     <li>a number that is not a whole non-negative number (or a price that is not a positive amount), a text that is
 *     too long or a boolean that is not true or false gives {@code LISTING_SEARCH_VALUE_INVALID};</li>
 *     <li>more values than the limit of a list gives {@code LISTING_SEARCH_TOO_MANY_VALUES} with the parameter name;</li>
 *     <li>an inverted range gives {@code LISTING_SEARCH_RANGE_INVALID} with the range name (price, year, mileage,
 *     displacement).</li>
 * </ul>
 */
public final class ListingSearchParser {

    public static final int MAX_BRANDS = 20;
    public static final int MAX_MODELS = 40;
    public static final int MAX_FEATURES = 30;
    /** Limit of the other lists, larger than any catalog so that only abuse is rejected. */
    public static final int MAX_CATALOG_VALUES = 20;
    public static final int MAX_NAME_LENGTH = 80;
    public static final int MAX_TEXT_LENGTH = 80;
    public static final int MAX_PAGE_SIZE = 50;
    /** Longest catalog code (catalog.version.code, V41). */
    public static final int MAX_CODE_LENGTH = 160;
    private static final BigDecimal MAX_PRICE = new BigDecimal("100000000000");
    private static final int MAX_NUMBER = 10000000;

    private ListingSearchParser() {
    }

    public static ListingFilter parse(ListingSearchRequest request, String defaultCurrency) {
        List<String> brands = new ArrayList<>(names("brand", request.brand, MAX_BRANDS));
        TreeSet<String> brandModels = new TreeSet<>();
        TreeSet<String> looseModels = new TreeSet<>();
        TreeSet<String> pairBrands = new TreeSet<>();
        for (String value : distinct("model", request.model, MAX_MODELS)) {
            int separator = value.indexOf(ListingFilter.MODEL_SEPARATOR);
            if (separator < 0) {
                looseModels.add(name("model", value));
                continue;
            }
            String brand = value.substring(0, separator).trim();
            String model = value.substring(separator + 1).trim();
            if (brand.isEmpty() || model.isEmpty()) {
                throw invalid("model", value);
            }
            String normalizedBrand = name("model", brand);
            brandModels.add(normalizedBrand + ListingFilter.MODEL_SEPARATOR + name("model", model));
            pairBrands.add(normalizedBrand);
        }
        // A brand chosen through one of its models only matches with the chosen models.
        brands.removeAll(pairBrands);
        // Catalog codes (add-catalogo-vehiculos): the same rule for a make chosen through one of its models.
        List<String> catalogModels = catalogCodes("modelCode", request.modelCode, MAX_MODELS, 1);
        TreeSet<String> catalogMakeSet = new TreeSet<>(catalogCodes("make", request.make, MAX_BRANDS, 0));
        for (String modelCode : catalogModels) {
            catalogMakeSet.remove(modelCode.substring(0, modelCode.indexOf('.')));
        }
        List<String> catalogMakes = List.copyOf(catalogMakeSet);

        String currency = currency(request.currency, defaultCurrency);
        BigDecimal minPrice = price("minPrice", request.minPrice);
        BigDecimal maxPrice = price("maxPrice", request.maxPrice);
        Integer yearFrom = number("yearFrom", request.yearFrom);
        Integer yearTo = number("yearTo", request.yearTo);
        Integer minMileage = number("minMileage", request.minMileage);
        Integer maxMileage = number("maxMileage", request.maxMileage);
        Integer minDisplacement = number("minDisplacement", request.minDisplacement);
        Integer maxDisplacement = number("maxDisplacement", request.maxDisplacement);
        List<String> inverted = new ArrayList<>();
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            inverted.add("price");
        }
        inverted(inverted, "year", yearFrom, yearTo);
        inverted(inverted, "mileage", minMileage, maxMileage);
        inverted(inverted, "displacement", minDisplacement, maxDisplacement);
        if (!inverted.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_SEARCH_RANGE_INVALID,
                    "A search range starts after it ends", inverted);
        }

        return new ListingFilter(
                List.copyOf(new TreeSet<>(brands)),
                List.copyOf(brandModels),
                List.copyOf(looseModels),
                catalog("province", request.province, Province.class),
                catalog("fuel", request.fuel, Fuel.class),
                catalog("transmission", request.transmission, Transmission.class),
                catalog("drivetrain", request.drivetrain, Drivetrain.class),
                catalog("bodyType", request.bodyType, BodyType.class),
                catalog("usage", request.usage, VehicleUsage.class),
                catalog("cargoBodyType", request.cargoBodyType, CargoBodyType.class),
                catalog("exteriorColor", request.exteriorColor, VehicleColor.class),
                catalog("condition", request.condition, VehicleCondition.class),
                plateDigits(request.plateLastDigit),
                features(request.feature),
                currency,
                minPrice,
                maxPrice,
                yearFrom,
                yearTo,
                minMileage,
                maxMileage,
                minDisplacement,
                maxDisplacement,
                number("minSeats", request.minSeats),
                number("minCargoCapacityKg", request.minCargoCapacityKg),
                flag("taxPaid", request.taxPaid),
                flag("inspectionCurrent", request.inspectionCurrent),
                flag("singleOwner", request.singleOwner),
                flag("acceptsTradeIn", request.acceptsTradeIn),
                flag("negotiable", request.negotiable),
                flag("certified", request.certified),
                flag("notarialTransfer", request.notarialTransfer),
                single("trustLevel", request.trustLevel, TrustLevel.class),
                single("certification", request.certification, CertificationLevel.class),
                textTokens(request.q),
                catalogMakes,
                List.copyOf(catalogModels),
                catalogCodes("version", request.version, MAX_MODELS, 2),
                categories(request.category),
                flag("premium", request.premium),
                single("sellerKind", request.sellerKind, SellerKind.class),
                single("stock", request.stock, VehicleStock.class),
                origin(request.nearLat, request.nearLng, request.radiusKm));
    }

    /**
     * The buyer's point (add-ubicacion-cercania): latitude and longitude come together, are decimal degrees in range
     * and are rounded to about 1 km; the radius is one of {@link SearchOrigin#RADII_KM} and is ignored without a
     * point. Anything else gives {@code LISTING_SEARCH_VALUE_INVALID}.
     */
    static SearchOrigin origin(String rawLatitude, String rawLongitude, String rawRadius) {
        boolean hasLatitude = rawLatitude != null && !rawLatitude.isBlank();
        boolean hasLongitude = rawLongitude != null && !rawLongitude.isBlank();
        if (!hasLatitude && !hasLongitude) {
            return null;
        }
        if (!hasLatitude || !hasLongitude) {
            throw invalid(hasLatitude ? "nearLng" : "nearLat", "");
        }
        double latitude = coordinate("nearLat", rawLatitude, 90);
        double longitude = coordinate("nearLng", rawLongitude, 180);
        Integer radius = null;
        if (rawRadius != null && !rawRadius.isBlank()) {
            radius = number("radiusKm", rawRadius);
            if (!SearchOrigin.RADII_KM.contains(radius)) {
                throw invalid("radiusKm", rawRadius);
            }
        }
        return new SearchOrigin(new GeoPoint(latitude, longitude), radius);
    }

    private static double coordinate(String parameter, String value, double limit) {
        String trimmed = value.trim();
        if (trimmed.length() > 20) {
            throw invalid(parameter, trimmed.substring(0, 20));
        }
        double coordinate;
        try {
            coordinate = Double.parseDouble(trimmed);
        } catch (NumberFormatException exception) {
            throw invalid(parameter, trimmed);
        }
        if (!Double.isFinite(coordinate) || Math.abs(coordinate) > limit) {
            throw invalid(parameter, trimmed);
        }
        return coordinate;
    }

    /** A family includes its members: CAR also finds trucks and vans (add-motos-cuadraciclos). */
    static List<ListingCategory> categories(List<String> raw) {
        java.util.EnumSet<ListingCategory> categories = java.util.EnumSet.noneOf(ListingCategory.class);
        for (ListingCategory family : catalog("category", raw, ListingCategory.class)) {
            for (ListingCategory member : ListingCategory.values()) {
                if (member.family() == family.family()) {
                    categories.add(member);
                }
            }
        }
        return List.copyOf(categories);
    }

    /**
     * Catalog codes (add-catalogo-vehiculos, design D6): upper-case letters, digits, hyphens and dots, with at least
     * {@code minDots} dots (0 for a make, 1 for a model, 2 for a version) and no empty part. Anything else gives
     * {@code LISTING_SEARCH_VALUE_INVALID}; a well-formed code that is not in the catalog simply matches nothing.
     */
    static List<String> catalogCodes(String parameter, List<String> raw, int max, int minDots) {
        TreeSet<String> codes = new TreeSet<>();
        for (String value : distinct(parameter, raw, max)) {
            if (!validCode(value, minDots)) {
                throw invalid(parameter, value);
            }
            codes.add(value);
        }
        return List.copyOf(codes);
    }

    public static boolean validCode(String value, int minDots) {
        if (value.isEmpty() || value.length() > MAX_CODE_LENGTH) {
            return false;
        }
        int dots = 0;
        char previous = '.';
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            boolean letterOrDigit = (current >= 'A' && current <= 'Z') || (current >= '0' && current <= '9');
            if (current == '.') {
                if (previous == '.' || previous == '-') {
                    return false;
                }
                dots++;
            } else if (current == '-') {
                if (previous == '.' || previous == '-') {
                    return false;
                }
            } else if (!letterOrDigit) {
                return false;
            }
            previous = current;
        }
        if (previous == '.' || previous == '-') {
            return false;
        }
        return minDots == 0 ? dots == 0 : dots >= minDots;
    }

    public static ListingSort sort(String value) {
        ListingSort sort = single("sort", value, ListingSort.class);
        return sort == null ? ListingSort.RELEVANCE : sort;
    }

    public static int page(int page) {
        return Math.max(page, 0);
    }

    public static int size(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }

    /**
     * Lower case without accents (a combining mark is dropped after the canonical decomposition), as the SQL side does
     * with {@code translate(lower(...))}.
     */
    public static String fold(String value) {
        String decomposed = Normalizer.normalize(value, Normalizer.Form.NFD);
        StringBuilder folded = new StringBuilder(decomposed.length());
        decomposed.codePoints()
                .filter(codePoint -> Character.getType(codePoint) != Character.NON_SPACING_MARK)
                .forEach(folded::appendCodePoint);
        return folded.toString().toLowerCase(Locale.ROOT);
    }

    // ---------- Lists ----------

    private static Set<String> distinct(String parameter, List<String> raw, int max) {
        Set<String> values = new LinkedHashSet<>();
        if (raw != null) {
            for (String value : raw) {
                if (value != null && !value.isBlank()) {
                    values.add(value.trim());
                }
            }
        }
        if (values.size() > max) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_SEARCH_TOO_MANY_VALUES,
                    "Too many values in a search parameter", List.of(parameter));
        }
        return values;
    }

    private static Set<String> names(String parameter, List<String> raw, int max) {
        Set<String> names = new LinkedHashSet<>();
        for (String value : distinct(parameter, raw, max)) {
            names.add(name(parameter, value));
        }
        return names;
    }

    /** Brand or model name as the search compares it: trimmed and in lower case. */
    private static String name(String parameter, String value) {
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME_LENGTH) {
            throw invalid(parameter, value);
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private static <E extends Enum<E>> List<E> catalog(String parameter, List<String> raw, Class<E> type) {
        return catalog(parameter, raw, type, MAX_CATALOG_VALUES);
    }

    private static <E extends Enum<E>> List<E> catalog(String parameter, List<String> raw, Class<E> type, int max) {
        Set<E> values = EnumSet.noneOf(type);
        for (String value : distinct(parameter, raw, max)) {
            values.add(constant(parameter, value, type));
        }
        return List.copyOf(values);
    }

    private static List<VehicleFeature> features(List<String> raw) {
        return catalog("feature", raw, VehicleFeature.class, MAX_FEATURES);
    }

    private static List<Integer> plateDigits(List<String> raw) {
        TreeSet<Integer> digits = new TreeSet<>();
        for (String value : distinct("plateLastDigit", raw, MAX_CATALOG_VALUES)) {
            if (value.length() != 1 || value.charAt(0) < '0' || value.charAt(0) > '9') {
                throw unknown("plateLastDigit", value);
            }
            digits.add(value.charAt(0) - '0');
        }
        return List.copyOf(digits);
    }

    // ---------- Single values ----------

    private static <E extends Enum<E>> E single(String parameter, String value, Class<E> type) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return constant(parameter, value.trim(), type);
    }

    private static <E extends Enum<E>> E constant(String parameter, String value, Class<E> type) {
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equals(value)) {
                return constant;
            }
        }
        throw unknown(parameter, value);
    }

    private static String currency(String value, String defaultCurrency) {
        if (value == null || value.isBlank()) {
            return defaultCurrency;
        }
        String trimmed = value.trim();
        if (!"CRC".equals(trimmed) && !"USD".equals(trimmed)) {
            throw unknown("currency", value);
        }
        return trimmed;
    }

    private static BigDecimal price(String parameter, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(value.trim());
        } catch (NumberFormatException exception) {
            throw invalid(parameter, value);
        }
        if (amount.signum() < 0 || amount.compareTo(MAX_PRICE) > 0) {
            throw invalid(parameter, value);
        }
        return amount;
    }

    private static Integer number(String parameter, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > 8) {
            throw invalid(parameter, value);
        }
        for (int index = 0; index < trimmed.length(); index++) {
            char current = trimmed.charAt(index);
            if (current < '0' || current > '9') {
                throw invalid(parameter, value);
            }
        }
        int number = Integer.parseInt(trimmed);
        if (number > MAX_NUMBER) {
            throw invalid(parameter, value);
        }
        return number;
    }

    private static boolean flag(String parameter, String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String trimmed = value.trim();
        if ("true".equalsIgnoreCase(trimmed)) {
            return true;
        }
        if ("false".equalsIgnoreCase(trimmed)) {
            return false;
        }
        throw invalid(parameter, value);
    }

    /**
     * Words of the free text: folded (lower case, no accents), without the LIKE wildcards, at most
     * {@link ListingSearchSql#MAX_TEXT_TOKENS} words (the rest are ignored).
     */
    static List<String> textTokens(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        if (value.length() > MAX_TEXT_LENGTH) {
            throw invalid("q", value.substring(0, 20));
        }
        StringBuilder cleaned = new StringBuilder();
        for (char current : fold(value).toCharArray()) {
            cleaned.append(current == '%' || current == '_' || Character.isWhitespace(current) ? ' ' : current);
        }
        List<String> tokens = new ArrayList<>();
        for (String token : cleaned.toString().trim().split(" ")) {
            if (!token.isBlank() && !tokens.contains(token.trim()) && tokens.size() < ListingSearchSql.MAX_TEXT_TOKENS) {
                tokens.add(token.trim());
            }
        }
        return tokens;
    }

    private static void inverted(List<String> ranges, String range, Integer from, Integer to) {
        if (from != null && to != null && from > to) {
            ranges.add(range);
        }
    }

    private static InvalidRequestException unknown(String parameter, String value) {
        return new InvalidRequestException(ListingErrorCodes.LISTING_SEARCH_VALUE_UNKNOWN,
                "Unknown search value", List.of(parameter + "=" + value));
    }

    private static InvalidRequestException invalid(String parameter, String value) {
        return new InvalidRequestException(ListingErrorCodes.LISTING_SEARCH_VALUE_INVALID,
                "Invalid search value", List.of(parameter + "=" + value));
    }
}
