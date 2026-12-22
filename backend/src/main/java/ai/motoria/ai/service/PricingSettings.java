package ai.motoria.ai.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Configuration of F3 (add-comparador-precio, block "F3" of application.properties). Every value has its default in
 * code; coefficients, minimums and weights are owner gate 0.3. The backoffice shows the values in force read only.
 */
@ApplicationScoped
public class PricingSettings {

    @ConfigProperty(name = "motoria.pricing.country", defaultValue = "CR")
    String country;

    @ConfigProperty(name = "motoria.pricing.min-comparables", defaultValue = "5")
    int minComparables;

    @ConfigProperty(name = "motoria.pricing.target-comparables", defaultValue = "15")
    int targetComparables;

    @ConfigProperty(name = "motoria.pricing.max-comparables", defaultValue = "60")
    int maxComparables;

    @ConfigProperty(name = "motoria.pricing.year-window", defaultValue = "2")
    int yearWindow;

    @ConfigProperty(name = "motoria.pricing.lookback-days", defaultValue = "365")
    int lookbackDays;

    @ConfigProperty(name = "motoria.pricing.include-sold", defaultValue = "true")
    boolean includeSold;

    @ConfigProperty(name = "motoria.pricing.rate.mileage-per-10k", defaultValue = "0.015")
    double mileageRatePer10k;

    @ConfigProperty(name = "motoria.pricing.rate.year", defaultValue = "0.06")
    double yearRate;

    @ConfigProperty(name = "motoria.pricing.rate.feature", defaultValue = "0.005")
    double featureRate;

    @ConfigProperty(name = "motoria.pricing.factor-floor", defaultValue = "0.5")
    double factorFloor;

    @ConfigProperty(name = "motoria.pricing.factor-ceiling", defaultValue = "1.5")
    double factorCeiling;

    @ConfigProperty(name = "motoria.pricing.damage.minor", defaultValue = "0.005")
    double damageMinor;

    @ConfigProperty(name = "motoria.pricing.damage.moderate", defaultValue = "0.02")
    double damageModerate;

    @ConfigProperty(name = "motoria.pricing.damage.severe", defaultValue = "0.06")
    double damageSevere;

    @ConfigProperty(name = "motoria.pricing.damage.structural", defaultValue = "0.15")
    double damageStructural;

    @ConfigProperty(name = "motoria.pricing.damage.cap", defaultValue = "0.35")
    double damageCap;

    @ConfigProperty(name = "motoria.pricing.reference.decay", defaultValue = "5")
    double referenceDecay;

    @ConfigProperty(name = "motoria.pricing.reference.max-weight", defaultValue = "1.0")
    double referenceMaxWeight;

    @ConfigProperty(name = "motoria.pricing.reference.trust", defaultValue = "0.5")
    double referenceTrust;

    @ConfigProperty(name = "motoria.pricing.reference.target", defaultValue = "3")
    int referenceTarget;

    @ConfigProperty(name = "motoria.pricing.reference.medium-min", defaultValue = "8")
    int referenceMediumMin;

    @ConfigProperty(name = "motoria.pricing.reference.max-variation", defaultValue = "0.25")
    double referenceMaxVariation;

    @ConfigProperty(name = "motoria.pricing.reference.medium-year-window", defaultValue = "0")
    int referenceYearWindow;

    @ConfigProperty(name = "motoria.pricing.range.default-spread", defaultValue = "0.08")
    double defaultSpread;

    @ConfigProperty(name = "motoria.pricing.range.min-spread", defaultValue = "0.03")
    double minSpread;

    @ConfigProperty(name = "motoria.pricing.range.min-for-percentiles", defaultValue = "4")
    int minForSpread;

    @ConfigProperty(name = "motoria.pricing.confidence.high", defaultValue = "0.70")
    double highConfidence;

    @ConfigProperty(name = "motoria.pricing.confidence.medium", defaultValue = "0.40")
    double mediumConfidence;

    @ConfigProperty(name = "motoria.pricing.alternatives.limit", defaultValue = "6")
    int alternativesLimit;

    @ConfigProperty(name = "motoria.pricing.alternatives.pool", defaultValue = "40")
    int alternativesPool;

    @ConfigProperty(name = "motoria.pricing.alternatives.price-band", defaultValue = "0.20")
    double alternativesPriceBand;

    @ConfigProperty(name = "motoria.pricing.alternatives.year-window", defaultValue = "2")
    int alternativesYearWindow;

    @ConfigProperty(name = "motoria.pricing.alternatives.mileage-band", defaultValue = "40000")
    int alternativesMileageBand;

    @ConfigProperty(name = "motoria.recommendation.candidate-pool", defaultValue = "20")
    int candidatePool;

    @ConfigProperty(name = "motoria.recommendation.limit", defaultValue = "5")
    int recommendationLimit;

    @ConfigProperty(name = "motoria.recommendation.weight.price-below", defaultValue = "3.0")
    double weightPriceBelow;

    @ConfigProperty(name = "motoria.recommendation.weight.price-within", defaultValue = "1.5")
    double weightPriceWithin;

    @ConfigProperty(name = "motoria.recommendation.weight.price-above", defaultValue = "3.0")
    double weightPriceAbove;

    @ConfigProperty(name = "motoria.recommendation.weight.certified", defaultValue = "2.0")
    double weightCertified;

    @ConfigProperty(name = "motoria.recommendation.weight.not-inspected", defaultValue = "0.5")
    double weightNotInspected;

    @ConfigProperty(name = "motoria.recommendation.weight.registry-verified", defaultValue = "1.0")
    double weightRegistryVerified;

    @ConfigProperty(name = "motoria.recommendation.weight.no-damages", defaultValue = "1.5")
    double weightNoDamages;

    @ConfigProperty(name = "motoria.recommendation.weight.damages", defaultValue = "2.5")
    double weightDamages;

    @ConfigProperty(name = "motoria.recommendation.weight.low-mileage", defaultValue = "1.5")
    double weightLowMileage;

    @ConfigProperty(name = "motoria.recommendation.weight.high-mileage", defaultValue = "1.5")
    double weightHighMileage;

    @ConfigProperty(name = "motoria.recommendation.weight.recent-year", defaultValue = "1.0")
    double weightRecentYear;

    @ConfigProperty(name = "motoria.recommendation.weight.old-year", defaultValue = "1.0")
    double weightOldYear;

    @ConfigProperty(name = "motoria.recommendation.weight.budget-headroom", defaultValue = "1.0")
    double weightBudgetHeadroom;

    @ConfigProperty(name = "motoria.recommendation.weight.usage-match", defaultValue = "2.0")
    double weightUsageMatch;

    @ConfigProperty(name = "motoria.recommendation.weight.usage-mismatch", defaultValue = "2.0")
    double weightUsageMismatch;

    @ConfigProperty(name = "motoria.recommendation.weight.equipment-match", defaultValue = "1.0")
    double weightEquipmentMatch;

    @ConfigProperty(name = "motoria.recommendation.weight.missing-features", defaultValue = "1.0")
    double weightMissingFeatures;

    @ConfigProperty(name = "motoria.recommendation.weight.fuel-efficient", defaultValue = "1.0")
    double weightFuelEfficient;

    @ConfigProperty(name = "motoria.recommendation.priority-boost", defaultValue = "1.5")
    double priorityBoost;

    @ConfigProperty(name = "motoria.recommendation.low-mileage-per-year", defaultValue = "12000")
    int lowMileagePerYear;

    @ConfigProperty(name = "motoria.recommendation.high-mileage-per-year", defaultValue = "20000")
    int highMileagePerYear;

    @ConfigProperty(name = "motoria.recommendation.recent-years", defaultValue = "3")
    int recentYears;

    @ConfigProperty(name = "motoria.recommendation.old-years", defaultValue = "12")
    int oldYears;

    @ConfigProperty(name = "motoria.recommendation.budget-headroom", defaultValue = "0.85")
    double budgetHeadroom;

    public String country() {
        return country;
    }

    public PricingParameters pricing() {
        return new PricingParameters(minComparables, targetComparables, maxComparables, yearWindow, lookbackDays,
                includeSold, mileageRatePer10k, yearRate, featureRate, factorFloor, factorCeiling, damageMinor,
                damageModerate, damageSevere, damageStructural, damageCap, referenceDecay, referenceMaxWeight,
                referenceTrust, referenceTarget, defaultSpread, minSpread, minForSpread, highConfidence,
                mediumConfidence, alternativesLimit, alternativesPool, alternativesPriceBand, alternativesYearWindow,
                alternativesMileageBand, referenceMediumMin, referenceMaxVariation, referenceYearWindow);
    }

    public RecommendationParameters recommendation() {
        return new RecommendationParameters(candidatePool, recommendationLimit, weightPriceBelow, weightPriceWithin,
                weightPriceAbove, weightCertified, weightNotInspected, weightRegistryVerified, weightNoDamages,
                weightDamages, weightLowMileage, weightHighMileage, weightRecentYear, weightOldYear,
                weightBudgetHeadroom, weightUsageMatch, weightUsageMismatch, weightEquipmentMatch,
                weightMissingFeatures, weightFuelEfficient, priorityBoost, lowMileagePerYear, highMileagePerYear,
                recentYears, oldYears, budgetHeadroom);
    }
}
