package ai.motoria.ai.service;

import ai.motoria.ai.domain.ConfidenceLevel;
import ai.motoria.ai.domain.PriceEstimateStatus;
import ai.motoria.ai.domain.PriceFactorCode;
import ai.motoria.ai.domain.PricePosition;
import ai.motoria.common.port.DamageSummary;
import ai.motoria.common.port.MarketListing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Fair price model of add-comparador-precio (design D4). Pure and deterministic: same inputs, same output, so every
 * estimate can be reproduced from what ai_inference records. No model call.
 * <ol>
 *     <li>Each own comparable (same brand and model, years close, PUBLISHED or SOLD) is adjusted to this listing:
 *     {@code adj = price * fKm * fYear * fEquip * fDamage}, with {@code fKm = 1 + rKm * (kmComparable - kmListing) /
 *     10000}, {@code fYear = 1 + rYear * (yearListing - yearComparable)}, {@code fEquip = 1 + rEquip * (featuresListing -
 *     featuresComparable)}, each clamped to [floor, ceiling], and {@code fDamage = (1 - d(listing)) / (1 -
 *     d(comparable))}, where {@code d} is the capped sum of the damage discounts of the inspection (0 when unknown).</li>
 *     <li>Own data: median, 25th and 75th percentile (linear) of the adjusted prices.</li>
 *     <li>Reference prices (ADMIN or external) are adjusted by year, by mileage when the source declares a range, and by
 *     the damages of this listing; their median is combined with weight {@code w = min(maxWeight, k / (k + n))}
 *     ({@code w = 1} without own comparables): {@code center = w * reference + (1 - w) * own}.</li>
 *     <li>Range: {@code center * p25 / median} to {@code center * p75 / median} with enough own comparables, otherwise
 *     {@code center * (1 -/+ defaultSpread)}; never narrower than {@code minSpread}.</li>
 *     <li>Confidence: {@code (1 - w) * min(1, n / target) * dispersion + w * trust * min(1, m / referenceTarget)}, with
 *     {@code dispersion = clamp(1 - (p75 - p25) / median, 0.3, 1)} (0.6 with few comparables).</li>
 * </ol>
 * Fewer own comparables than the minimum: REFERENCE_BASED when there are at least {@code referenceMediumMin} reference
 * prices of the same model and year (within {@code referenceYearWindow}) whose coefficient of variation is at most
 * {@code referenceMaxVariation} (the confidence then reaches MEDIUM at most, never HIGH); otherwise LOW_CONFIDENCE (level
 * LOW) with reference prices and INSUFFICIENT_DATA (no range) without.
 */
public final class FairPriceModel {

    public static final String VERSION = "fair-price-v1";

    private static final double TEN_THOUSAND_KM = 10000.0;
    private static final double MAX_DAMAGE_CAP = 0.9;

    private final PricingParameters parameters;

    public FairPriceModel(PricingParameters parameters) {
        this.parameters = Objects.requireNonNull(parameters);
    }

    public FairPriceEstimate estimate(MarketListing subject, DamageSummary subjectDamage,
                                      List<PricedComparable> comparables, List<ReferencePoint> references) {
        Objects.requireNonNull(subject);
        String currency = subject.currency();
        List<PricedComparable> own = comparables == null ? List.of() : comparables.stream()
                .filter(comparable -> comparable != null && comparable.listing() != null)
                .filter(comparable -> positive(comparable.listing().price()))
                .filter(comparable -> currency != null && currency.equals(comparable.listing().currency()))
                .filter(comparable -> !comparable.listing().id().equals(subject.id()))
                .toList();
        List<ReferencePoint> refs = references == null ? List.of() : references.stream()
                .filter(reference -> reference != null && positive(reference.price()))
                .toList();
        int n = own.size();
        int m = refs.size();
        int sold = (int) own.stream().filter(comparable -> comparable.listing().isSold()).count();
        List<UUID> ids = own.stream().map(comparable -> comparable.listing().id()).toList();
        List<String> refIds = refs.stream().map(ReferencePoint::ref).toList();

        if (subject.brand() == null || subject.model() == null || (n == 0 && m == 0)) {
            return withoutRange(PriceEstimateStatus.NO_DATA, subject, n, sold, m, ids, refIds);
        }
        if (n < parameters.minComparables() && m == 0) {
            return withoutRange(PriceEstimateStatus.INSUFFICIENT_DATA, subject, n, sold, m, ids, refIds);
        }

        double[] adjusted = own.stream().mapToDouble(comparable -> adjust(comparable, subject, subjectDamage))
                .sorted().toArray();
        double ownMedian = n > 0 ? percentile(adjusted, 0.5) : 0.0;
        double p25 = n > 0 ? percentile(adjusted, 0.25) : 0.0;
        double p75 = n > 0 ? percentile(adjusted, 0.75) : 0.0;
        double[] referenceAdjusted = refs.stream()
                .mapToDouble(reference -> adjustReference(reference, subject, subjectDamage))
                .sorted().toArray();
        double referenceMedian = m > 0 ? percentile(referenceAdjusted, 0.5) : 0.0;

        double referenceWeight = referenceWeight(n, m);
        double center = referenceWeight * referenceMedian + (1.0 - referenceWeight) * ownMedian;
        if (center <= 0.0) {
            return withoutRange(PriceEstimateStatus.NO_DATA, subject, n, sold, m, ids, refIds);
        }
        double lowRatio;
        double highRatio;
        if (n >= parameters.minForSpread() && ownMedian > 0.0) {
            lowRatio = p25 / ownMedian;
            highRatio = p75 / ownMedian;
        } else {
            lowRatio = 1.0 - parameters.defaultSpread();
            highRatio = 1.0 + parameters.defaultSpread();
        }
        lowRatio = Math.min(lowRatio, 1.0 - parameters.minSpread());
        highRatio = Math.max(highRatio, 1.0 + parameters.minSpread());

        double ownConfidence = 0.0;
        if (n > 0) {
            double amount = Math.min(1.0, (double) n / Math.max(1, parameters.targetComparables()));
            double dispersion = n >= parameters.minForSpread() && ownMedian > 0.0
                    ? clamp(1.0 - (p75 - p25) / ownMedian, 0.3, 1.0)
                    : 0.6;
            ownConfidence = amount * dispersion;
        }
        double referenceConfidence = m == 0 ? 0.0
                : parameters.referenceTrust() * Math.min(1.0, (double) m / Math.max(1, parameters.referenceTarget()));
        double confidence = clamp((1.0 - referenceWeight) * ownConfidence + referenceWeight * referenceConfidence,
                0.0, 1.0);

        PriceEstimateStatus status;
        ConfidenceLevel level;
        if (n >= parameters.minComparables()) {
            status = PriceEstimateStatus.ESTIMATED;
            level = level(confidence);
        } else if (strongReferences(refs, subject, subjectDamage)) {
            // Enough consistent reference prices: they may carry the estimate up to MEDIUM, never to HIGH without own
            // comparables.
            status = PriceEstimateStatus.REFERENCE_BASED;
            confidence = Math.min(Math.max(confidence, referenceConfidence), belowHigh());
            level = level(confidence);
        } else {
            status = PriceEstimateStatus.LOW_CONFIDENCE;
            level = ConfidenceLevel.LOW;
        }

        BigDecimal low = money(center * lowRatio);
        BigDecimal centerValue = money(center);
        BigDecimal high = money(center * highRatio);
        BigDecimal price = subject.price();
        PricePosition position = null;
        BigDecimal deviation = null;
        if (positive(price)) {
            if (price.compareTo(low) < 0) {
                position = PricePosition.BELOW;
            } else if (price.compareTo(high) > 0) {
                position = PricePosition.ABOVE;
            } else {
                position = PricePosition.WITHIN;
            }
            deviation = fraction((price.doubleValue() - center) / center);
        }
        return new FairPriceEstimate(status, currency, price, low, centerValue, high, ratio(confidence), level,
                position, deviation, n, sold, m, ratio(referenceWeight),
                factors(subject, subjectDamage, own, sold, m, referenceWeight), ids, refIds, sources(refs));
    }

    /**
     * At least {@code referenceMediumMin} reference prices of the same model and year (within
     * {@code referenceYearWindow}), adjusted by mileage, with a coefficient of variation of at most
     * {@code referenceMaxVariation}.
     */
    boolean strongReferences(List<ReferencePoint> refs, MarketListing subject, DamageSummary subjectDamage) {
        if (subject.modelYear() == null || parameters.referenceMediumMin() <= 0) {
            return false;
        }
        double[] values = refs.stream()
                .filter(reference -> Math.abs(reference.modelYear() - subject.modelYear())
                        <= Math.max(0, parameters.referenceYearWindow()))
                .mapToDouble(reference -> adjustReference(reference, subject, subjectDamage))
                .toArray();
        return values.length >= parameters.referenceMediumMin()
                && coefficientOfVariation(values) <= parameters.referenceMaxVariation();
    }

    /** Population standard deviation over the mean; infinite for an empty or non-positive sample. */
    static double coefficientOfVariation(double[] values) {
        if (values.length == 0) {
            return Double.POSITIVE_INFINITY;
        }
        double mean = Arrays.stream(values).average().orElse(0.0);
        if (mean <= 0.0) {
            return Double.POSITIVE_INFINITY;
        }
        double variance = Arrays.stream(values).map(value -> (value - mean) * (value - mean)).sum()
                / values.length;
        return Math.sqrt(variance) / mean;
    }

    /** Highest confidence that is still MEDIUM. */
    private double belowHigh() {
        return Math.max(0.0, parameters.highConfidence() - 0.01);
    }

    /** Declared sources of the reference prices, without repeats, in order of appearance. */
    static List<String> sources(List<ReferencePoint> refs) {
        return refs.stream().map(ReferencePoint::source).filter(Objects::nonNull).map(String::strip)
                .filter(source -> !source.isEmpty()).distinct().toList();
    }

    // ---------- Adjustments ----------

    double adjust(PricedComparable comparable, MarketListing subject, DamageSummary subjectDamage) {
        MarketListing listing = comparable.listing();
        double value = listing.price().doubleValue();
        value *= mileageFactor(listing.mileage(), subject.mileage());
        value *= yearFactor(listing.modelYear(), subject.modelYear());
        value *= featureFactor(listing.featureCount(), subject.featureCount());
        value *= (1.0 - damageDiscount(subjectDamage)) / (1.0 - damageDiscount(comparable.damage()));
        return value;
    }

    double adjustReference(ReferencePoint reference, MarketListing subject, DamageSummary subjectDamage) {
        double value = reference.price().doubleValue();
        value *= yearFactor(reference.modelYear(), subject.modelYear());
        value *= mileageFactor(reference.mileageMidpoint(), subject.mileage());
        value *= 1.0 - damageDiscount(subjectDamage);
        return value;
    }

    /** More km on the comparable than on this listing: this listing is worth more. */
    double mileageFactor(Integer fromMileage, Integer toMileage) {
        if (fromMileage == null || toMileage == null) {
            return 1.0;
        }
        return clampFactor(1.0 + parameters.mileageRatePer10k() * (fromMileage - toMileage) / TEN_THOUSAND_KM);
    }

    /** This listing newer than the comparable: it is worth more. */
    double yearFactor(Integer fromYear, Integer toYear) {
        if (fromYear == null || toYear == null) {
            return 1.0;
        }
        return clampFactor(1.0 + parameters.yearRate() * (toYear - fromYear));
    }

    double featureFactor(int fromFeatures, int toFeatures) {
        return clampFactor(1.0 + parameters.featureRate() * (toFeatures - fromFeatures));
    }

    /** Capped sum of the discounts per damage; 0 when the damages are unknown (no valid inspection). */
    double damageDiscount(DamageSummary damage) {
        if (damage == null) {
            return 0.0;
        }
        double sum = damage.minor() * parameters.damageMinor()
                + damage.moderate() * parameters.damageModerate()
                + damage.severe() * parameters.damageSevere()
                + damage.structural() * parameters.damageStructural();
        return Math.min(Math.min(parameters.damageCap(), MAX_DAMAGE_CAP), Math.max(0.0, sum));
    }

    double referenceWeight(int ownCount, int referenceCount) {
        if (referenceCount == 0) {
            return 0.0;
        }
        if (ownCount == 0) {
            return 1.0;
        }
        double decay = Math.max(0.0, parameters.referenceDecay());
        return clamp(Math.min(parameters.referenceMaxWeight(), decay / (decay + ownCount)), 0.0, 1.0);
    }

    ConfidenceLevel level(double confidence) {
        if (confidence >= parameters.highConfidence()) {
            return ConfidenceLevel.HIGH;
        }
        if (confidence >= parameters.mediumConfidence()) {
            return ConfidenceLevel.MEDIUM;
        }
        return ConfidenceLevel.LOW;
    }

    // ---------- Factors ----------

    private List<PriceFactor> factors(MarketListing subject, DamageSummary subjectDamage, List<PricedComparable> own,
                                      int sold, int referenceCount, double referenceWeight) {
        List<PriceFactor> moving = new ArrayList<>();
        if (!own.isEmpty()) {
            Double medianMileage = median(own.stream().map(comparable -> comparable.listing().mileage()).toList());
            if (subject.mileage() != null && medianMileage != null) {
                double impact = clampFactor(1.0 + parameters.mileageRatePer10k()
                        * (medianMileage - subject.mileage()) / TEN_THOUSAND_KM) - 1.0;
                moving.add(new PriceFactor(PriceFactorCode.MILEAGE, fraction(impact),
                        BigDecimal.valueOf(subject.mileage()), oneDecimal(medianMileage), null));
            }
            Double medianYear = median(own.stream().map(comparable -> comparable.listing().modelYear()).toList());
            if (subject.modelYear() != null && medianYear != null) {
                double impact = clampFactor(1.0 + parameters.yearRate() * (subject.modelYear() - medianYear)) - 1.0;
                moving.add(new PriceFactor(PriceFactorCode.YEAR, fraction(impact),
                        BigDecimal.valueOf(subject.modelYear()), oneDecimal(medianYear), null));
            }
            Double medianFeatures = median(own.stream().map(comparable -> comparable.listing().featureCount()).toList());
            if (medianFeatures != null) {
                double impact = clampFactor(1.0 + parameters.featureRate()
                        * (subject.featureCount() - medianFeatures)) - 1.0;
                moving.add(new PriceFactor(PriceFactorCode.EQUIPMENT, fraction(impact),
                        BigDecimal.valueOf(subject.featureCount()), oneDecimal(medianFeatures), null));
            }
        }
        if (subjectDamage != null) {
            moving.add(new PriceFactor(PriceFactorCode.DAMAGE, fraction(-damageDiscount(subjectDamage)),
                    BigDecimal.valueOf(subjectDamage.total()), null, subjectDamage.total()));
        }
        moving.sort(Comparator.comparing((PriceFactor factor) -> factor.impact().abs()).reversed()
                .thenComparing(factor -> factor.code().ordinal()));

        List<PriceFactor> factors = new ArrayList<>(moving);
        if (subjectDamage == null) {
            factors.add(new PriceFactor(PriceFactorCode.DAMAGE_UNKNOWN, null, null, null, null));
        }
        factors.add(new PriceFactor(PriceFactorCode.OWN_COMPARABLES, null, null, null, own.size()));
        if (sold > 0) {
            factors.add(new PriceFactor(PriceFactorCode.SOLD_LAST_PRICE, null, null, null, sold));
        }
        if (referenceCount > 0) {
            factors.add(new PriceFactor(PriceFactorCode.REFERENCE_PRICES, null, null, ratio(referenceWeight),
                    referenceCount));
        }
        factors.add(new PriceFactor(PriceFactorCode.MARKET_SUPPLY, null, null, null, own.size() - sold));
        return factors;
    }

    private FairPriceEstimate withoutRange(PriceEstimateStatus status, MarketListing subject, int n, int sold, int m,
                                           List<UUID> ids, List<String> refIds) {
        List<PriceFactor> factors = new ArrayList<>();
        factors.add(new PriceFactor(PriceFactorCode.OWN_COMPARABLES, null, null, null, n));
        if (m > 0) {
            factors.add(new PriceFactor(PriceFactorCode.REFERENCE_PRICES, null, null, null, m));
        }
        return new FairPriceEstimate(status, subject.currency(), subject.price(), null, null, null,
                ratio(0.0), ConfidenceLevel.LOW, null, null, n, sold, m, ratio(0.0), factors, ids, refIds, List.of());
    }

    // ---------- Arithmetic ----------

    /** Linear percentile of sorted values (q from 0 to 1). */
    static double percentile(double[] sorted, double q) {
        if (sorted.length == 0) {
            return 0.0;
        }
        if (sorted.length == 1) {
            return sorted[0];
        }
        double position = q * (sorted.length - 1);
        int lower = (int) Math.floor(position);
        int upper = (int) Math.ceil(position);
        return sorted[lower] + (sorted[upper] - sorted[lower]) * (position - lower);
    }

    static Double median(List<Integer> values) {
        double[] sorted = values.stream().filter(Objects::nonNull).mapToDouble(Integer::doubleValue).sorted().toArray();
        return sorted.length == 0 ? null : percentile(sorted, 0.5);
    }

    private double clampFactor(double value) {
        return clamp(value, parameters.factorFloor(), parameters.factorCeiling());
    }

    static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    static boolean positive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    static BigDecimal money(double value) {
        return BigDecimal.valueOf(value).setScale(0, RoundingMode.HALF_UP);
    }

    static BigDecimal fraction(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal ratio(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal oneDecimal(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP);
    }
}
