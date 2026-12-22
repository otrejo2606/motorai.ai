package ai.motoria.ai.service;

/**
 * Parameters of the fair price and of the comparables (add-comparador-precio, design D4 and D6). Built from
 * configuration by {@link PricingSettings}, with the defaults of {@link #defaults()}; the coefficients and minimums are
 * owner gate 0.3. Rates are fractions (0.015 = 1.5 %).
 *
 * @param minComparables        own comparables below which the estimate is "low confidence" (with reference prices)
 *                              or not shown (without them)
 * @param targetComparables     own comparables that give full weight to the amount of data in the confidence
 * @param maxComparables        most comparables read per status
 * @param yearWindow            comparables of the same brand and model up to this many years apart
 * @param lookbackDays          comparables published in the last days
 * @param includeSold           also SOLD listings, with their last published price (there is no closing price)
 * @param mileageRatePer10k     price change for each 10 000 km of difference
 * @param yearRate              price change for each model year of difference
 * @param featureRate           price change for each declared feature of difference
 * @param factorFloor           lowest multiplier of a single adjustment
 * @param factorCeiling         highest multiplier of a single adjustment
 * @param damageMinor           price discount per MINOR damage of the inspection
 * @param damageModerate        price discount per MODERATE damage
 * @param damageSevere          price discount per SEVERE damage
 * @param damageStructural      price discount per STRUCTURAL damage
 * @param damageCap             highest total damage discount
 * @param referenceDecay        k of the reference weight k / (k + n): the weight falls as own comparables grow
 * @param referenceMaxWeight    highest weight of the reference prices when there are own comparables
 * @param referenceTrust        confidence given to reference prices (declared third-party data)
 * @param referenceTarget       reference prices that give full weight to their amount in the confidence
 * @param defaultSpread         half width of the range when there are too few comparables for percentiles
 * @param minSpread             smallest half width of the range
 * @param minForSpread          own comparables needed to take the range from the 25th and 75th percentiles
 * @param highConfidence        confidence from which the level is HIGH
 * @param mediumConfidence      confidence from which the level is MEDIUM
 * @param alternativesLimit     alternatives shown in the listing detail
 * @param alternativesPool      alternatives read before ranking them
 * @param alternativesPriceBand price band of the alternatives (fraction of the price, both sides)
 * @param alternativesYearWindow years apart of the alternatives
 * @param alternativesMileageBand km apart of the alternatives
 * @param referenceMediumMin    reference prices of the same model and year (within {@code referenceYearWindow}) that
 *                              let an estimate with too few own comparables reach MEDIUM confidence (never HIGH)
 * @param referenceMaxVariation highest coefficient of variation (standard deviation / mean) of those reference prices
 * @param referenceYearWindow   model years apart that count as «the same year» for that rule (0 = exact year)
 */
public record PricingParameters(
        int minComparables,
        int targetComparables,
        int maxComparables,
        int yearWindow,
        int lookbackDays,
        boolean includeSold,
        double mileageRatePer10k,
        double yearRate,
        double featureRate,
        double factorFloor,
        double factorCeiling,
        double damageMinor,
        double damageModerate,
        double damageSevere,
        double damageStructural,
        double damageCap,
        double referenceDecay,
        double referenceMaxWeight,
        double referenceTrust,
        int referenceTarget,
        double defaultSpread,
        double minSpread,
        int minForSpread,
        double highConfidence,
        double mediumConfidence,
        int alternativesLimit,
        int alternativesPool,
        double alternativesPriceBand,
        int alternativesYearWindow,
        int alternativesMileageBand,
        int referenceMediumMin,
        double referenceMaxVariation,
        int referenceYearWindow) {

    public static PricingParameters defaults() {
        return new PricingParameters(5, 15, 60, 2, 365, true,
                0.015, 0.06, 0.005, 0.5, 1.5,
                0.005, 0.02, 0.06, 0.15, 0.35,
                5.0, 1.0, 0.5, 3,
                0.08, 0.03, 4,
                0.70, 0.40,
                6, 40, 0.20, 2, 40000,
                8, 0.25, 0);
    }
}
