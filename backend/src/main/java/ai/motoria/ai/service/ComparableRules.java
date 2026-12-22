package ai.motoria.ai.service;

import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.MarketQuery;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Rules of the comparable set (add-comparador-precio, design D6). Pure. Two uses:
 * <ul>
 *     <li>comparables of the fair price: same country, brand and model in any currency (the catalog model code when the
 *     subject has one, with the text as fallback: add-catalogo-vehiculos), years within {@code yearWindow},
 *     published in the last {@code lookbackDays}, PUBLISHED and (by configuration) SOLD;</li>
 *     <li>alternatives of the listing detail: same country, currency and category, same body type when declared (the
 *     segment), price within {@code alternativesPriceBand}, years within {@code alternativesYearWindow} and km within
 *     {@code alternativesMileageBand}, only PUBLISHED; ranked by closeness and shown with the criteria used.</li>
 * </ul>
 * Paid or featured listings have no effect on either set.
 */
public final class ComparableRules {

    public static final String VERSION = "comparables-v1";

    /** Penalty in the closeness of an alternative of another brand or model. */
    static final double OTHER_MODEL_PENALTY = 0.25;

    private final PricingParameters parameters;

    public ComparableRules(PricingParameters parameters) {
        this.parameters = Objects.requireNonNull(parameters);
    }

    /**
     * Criteria shown to the buyer next to the alternatives.
     */
    public record Criteria(
            String category,
            String bodyType,
            String currency,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Integer yearFrom,
            Integer yearTo,
            Integer minMileage,
            Integer maxMileage,
            int limit) {
    }

    public MarketQuery pricingQuery(MarketListing subject) {
        Integer year = subject.modelYear();
        // Audit finding 5: comparables of any currency; FairPriceService converts them to the currency of the listing
        // with the reference rate in force (ComparableCurrency), so the market is not split in two by the currency.
        return new MarketQuery(subject.countryCode(), null, subject.id(), subject.brand(),
                subject.model(), null, List.of(), List.of(), List.of(), null, null,
                year == null ? null : year - parameters.yearWindow(),
                year == null ? null : year + parameters.yearWindow(),
                null, null, parameters.lookbackDays(), parameters.includeSold(), parameters.maxComparables(),
                subject.catalogModelCode());
    }

    public Criteria alternativesCriteria(MarketListing subject) {
        BigDecimal price = subject.price();
        BigDecimal band = BigDecimal.valueOf(parameters.alternativesPriceBand());
        BigDecimal minPrice = price == null ? null
                : price.multiply(BigDecimal.ONE.subtract(band)).setScale(0, RoundingMode.DOWN).max(BigDecimal.ZERO);
        BigDecimal maxPrice = price == null ? null
                : price.multiply(BigDecimal.ONE.add(band)).setScale(0, RoundingMode.UP);
        Integer year = subject.modelYear();
        Integer mileage = subject.mileage();
        return new Criteria(
                subject.category(),
                subject.bodyType(),
                subject.currency(),
                minPrice,
                maxPrice,
                year == null ? null : year - parameters.alternativesYearWindow(),
                year == null ? null : year + parameters.alternativesYearWindow(),
                mileage == null ? null : Math.max(0, mileage - parameters.alternativesMileageBand()),
                mileage == null ? null : mileage + parameters.alternativesMileageBand(),
                parameters.alternativesLimit());
    }

    public MarketQuery alternativesQuery(MarketListing subject, Criteria criteria) {
        return new MarketQuery(subject.countryCode(), criteria.currency(), subject.id(), null, null,
                criteria.category(), criteria.bodyType() == null ? List.of() : List.of(criteria.bodyType()),
                List.of(), List.of(), criteria.minPrice(), criteria.maxPrice(), criteria.yearFrom(), criteria.yearTo(),
                criteria.minMileage(), criteria.maxMileage(), null, false, parameters.alternativesPool());
    }

    /**
     * The closest published alternatives, at most {@code criteria.limit()}: closeness in price, year and km (each as a
     * fraction of its band) plus a penalty for another brand or model; ties by price and id. {@code sponsored} is not
     * read.
     */
    public List<MarketListing> rankAlternatives(MarketListing subject, List<MarketListing> candidates,
                                                Criteria criteria) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        return candidates.stream()
                .filter(candidate -> candidate != null && candidate.isPublished())
                .filter(candidate -> !candidate.id().equals(subject.id()))
                .sorted(Comparator.comparingDouble((MarketListing candidate) -> distance(subject, candidate))
                        .thenComparing(MarketListing::price, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(MarketListing::id))
                .limit(Math.max(0, criteria.limit()))
                .toList();
    }

    double distance(MarketListing subject, MarketListing candidate) {
        double distance = 0.0;
        if (FairPriceModel.positive(subject.price()) && candidate.price() != null) {
            double band = Math.max(0.01, parameters.alternativesPriceBand()) * subject.price().doubleValue();
            distance += Math.abs(candidate.price().doubleValue() - subject.price().doubleValue()) / band;
        }
        if (subject.modelYear() != null && candidate.modelYear() != null) {
            distance += Math.abs(candidate.modelYear() - subject.modelYear())
                    / (double) Math.max(1, parameters.alternativesYearWindow());
        }
        if (subject.mileage() != null && candidate.mileage() != null) {
            distance += Math.abs(candidate.mileage() - subject.mileage())
                    / (double) Math.max(1, parameters.alternativesMileageBand());
        }
        if (!sameModel(subject, candidate)) {
            distance += OTHER_MODEL_PENALTY;
        }
        return distance;
    }

    /**
     * Same catalog model when both listings have one (add-catalogo-vehiculos, design D7); otherwise brand and model
     * text without case, as before.
     */
    static boolean sameModel(MarketListing first, MarketListing second) {
        if (first.catalogModelCode() != null && second.catalogModelCode() != null) {
            return first.catalogModelCode().equals(second.catalogModelCode());
        }
        return lower(first.brand()).equals(lower(second.brand())) && lower(first.model()).equals(lower(second.model()))
                && !lower(first.brand()).isEmpty();
    }

    private static String lower(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
