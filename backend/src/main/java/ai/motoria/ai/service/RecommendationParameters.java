package ai.motoria.ai.service;

/**
 * Weights and limits of the buyer assistant rules (add-comparador-precio, design D7). Built from configuration by
 * {@link PricingSettings} with the defaults of {@link #defaults()}; owner gate 0.3. A reason in favour adds its weight
 * to the score and a reason against subtracts it; a reason tied to a priority the buyer chose is multiplied by
 * {@code priorityBoost}. There is deliberately no weight for paid or featured listings.
 *
 * @param candidatePool          published listings read inside the budget before ranking
 * @param limit                  recommendations returned
 * @param lowMileagePerYear      at or below this many km per year of age the mileage counts in favour
 * @param highMileagePerYear     above this many km per year of age the mileage counts against
 * @param recentYears            age in years up to which the year counts in favour
 * @param oldYears               age in years from which the year counts against
 * @param budgetHeadroom         price at or below this fraction of the budget counts in favour
 */
public record RecommendationParameters(
        int candidatePool,
        int limit,
        double weightPriceBelow,
        double weightPriceWithin,
        double weightPriceAbove,
        double weightCertified,
        double weightNotInspected,
        double weightRegistryVerified,
        double weightNoDamages,
        double weightDamages,
        double weightLowMileage,
        double weightHighMileage,
        double weightRecentYear,
        double weightOldYear,
        double weightBudgetHeadroom,
        double weightUsageMatch,
        double weightUsageMismatch,
        double weightEquipmentMatch,
        double weightMissingFeatures,
        double weightFuelEfficient,
        double priorityBoost,
        int lowMileagePerYear,
        int highMileagePerYear,
        int recentYears,
        int oldYears,
        double budgetHeadroom) {

    public static RecommendationParameters defaults() {
        return new RecommendationParameters(20, 5,
                3.0, 1.5, 3.0,
                2.0, 0.5, 1.0,
                1.5, 2.5,
                1.5, 1.5,
                1.0, 1.0,
                1.0,
                2.0, 2.0,
                1.0, 1.0,
                1.0,
                1.5,
                12000, 20000, 3, 12, 0.85);
    }
}
