package ai.motoria.ai.service;

import ai.motoria.ai.domain.ConfidenceLevel;
import ai.motoria.ai.domain.PriceEstimateStatus;
import ai.motoria.ai.domain.PriceFactorCode;
import ai.motoria.ai.domain.PricePosition;
import ai.motoria.common.port.DamageSummary;
import ai.motoria.common.port.MarketListing;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fair price model and confidence (add-comparador-precio, design D4 and D5).
 */
class FairPriceModelTest {

    private final FairPriceModel model = new FairPriceModel(PricingParameters.defaults());

    private static List<PricedComparable> sameCars(int count, String... prices) {
        List<PricedComparable> comparables = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            String price = prices[index % prices.length];
            comparables.add(new PricedComparable(PricingFixtures.listing().price(price).build(), null));
        }
        return comparables;
    }

    @Test
    void shouldGiveNoDataWithoutComparablesNorReferences() {
        MarketListing subject = PricingFixtures.listing().build();

        FairPriceEstimate estimate = model.estimate(subject, null, List.of(), List.of());

        assertEquals(PriceEstimateStatus.NO_DATA, estimate.status());
        assertNull(estimate.low());
        assertNull(estimate.high());
        assertNull(estimate.position());
        assertNotNull(estimate.confidence(), "never a figure without confidence, not even an empty one");
        assertEquals(ConfidenceLevel.LOW, estimate.confidenceLevel());
    }

    @Test
    void shouldGiveNoRangeBelowTheMinimumWithoutReferencePrices() {
        MarketListing subject = PricingFixtures.listing().build();

        FairPriceEstimate estimate = model.estimate(subject, null, sameCars(4, "15000000"), List.of());

        assertEquals(PriceEstimateStatus.INSUFFICIENT_DATA, estimate.status());
        assertNull(estimate.center());
        assertEquals(4, estimate.ownComparables());
    }

    @Test
    void shouldGiveLowConfidenceBelowTheMinimumWithReferencePrices() {
        MarketListing subject = PricingFixtures.listing().build();
        List<ReferencePoint> references = List.of(
                new ReferencePoint("r1", new BigDecimal("15000000"), 2020, null, null, "Lista ADMIN"));

        FairPriceEstimate estimate = model.estimate(subject, null, sameCars(2, "15000000"), references);

        assertEquals(PriceEstimateStatus.LOW_CONFIDENCE, estimate.status());
        assertEquals(ConfidenceLevel.LOW, estimate.confidenceLevel());
        assertNotNull(estimate.low());
        assertTrue(estimate.factors().stream().anyMatch(f -> f.code() == PriceFactorCode.REFERENCE_PRICES));
    }

    private static List<ReferencePoint> references(int count, int year, String... prices) {
        List<ReferencePoint> references = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            references.add(new ReferencePoint("r" + index, new BigDecimal(prices[index % prices.length]), year, null,
                    null, index % 2 == 0 ? "crautos" : "Lista ADMIN"));
        }
        return references;
    }

    @Test
    void shouldReachMediumWithEnoughConsistentReferencePricesOfTheSameYear() {
        MarketListing subject = PricingFixtures.listing().build();

        FairPriceEstimate estimate = model.estimate(subject, null, sameCars(2, "15000000"),
                references(8, 2020, "14500000", "15000000", "15500000"));

        assertEquals(PriceEstimateStatus.REFERENCE_BASED, estimate.status());
        assertEquals(ConfidenceLevel.MEDIUM, estimate.confidenceLevel());
        assertTrue(estimate.confidence().doubleValue() < PricingParameters.defaults().highConfidence());
        assertNotNull(estimate.low());
        assertEquals(List.of("crautos", "Lista ADMIN"), estimate.referenceSources());
    }

    @Test
    void shouldNeverGiveHighWithoutEnoughOwnComparables() {
        MarketListing subject = PricingFixtures.listing().build();

        FairPriceEstimate estimate = model.estimate(subject, null, List.of(),
                references(40, 2020, "15000000", "15010000"));

        assertEquals(PriceEstimateStatus.REFERENCE_BASED, estimate.status());
        assertEquals(ConfidenceLevel.MEDIUM, estimate.confidenceLevel());
    }

    @Test
    void shouldStayLowWithFewOrDispersedOrOtherYearReferencePrices() {
        MarketListing subject = PricingFixtures.listing().build();
        List<PricedComparable> own = sameCars(2, "15000000");

        FairPriceEstimate few = model.estimate(subject, null, own, references(7, 2020, "15000000"));
        FairPriceEstimate dispersed = model.estimate(subject, null, own,
                references(8, 2020, "6000000", "15000000", "26000000"));
        FairPriceEstimate otherYear = model.estimate(subject, null, own, references(8, 2019, "15000000"));

        for (FairPriceEstimate estimate : List.of(few, dispersed, otherYear)) {
            assertEquals(PriceEstimateStatus.LOW_CONFIDENCE, estimate.status());
            assertEquals(ConfidenceLevel.LOW, estimate.confidenceLevel());
        }
    }

    @Test
    void theThresholdsOfTheReferenceRuleAreConfigurable() {
        PricingParameters d = PricingParameters.defaults();
        PricingParameters lenient = new PricingParameters(d.minComparables(), d.targetComparables(),
                d.maxComparables(), d.yearWindow(), d.lookbackDays(), d.includeSold(), d.mileageRatePer10k(),
                d.yearRate(), d.featureRate(), d.factorFloor(), d.factorCeiling(), d.damageMinor(), d.damageModerate(),
                d.damageSevere(), d.damageStructural(), d.damageCap(), d.referenceDecay(), d.referenceMaxWeight(),
                d.referenceTrust(), d.referenceTarget(), d.defaultSpread(), d.minSpread(), d.minForSpread(),
                d.highConfidence(), d.mediumConfidence(), d.alternativesLimit(), d.alternativesPool(),
                d.alternativesPriceBand(), d.alternativesYearWindow(), d.alternativesMileageBand(), 3, 0.25, 1);

        FairPriceEstimate estimate = new FairPriceModel(lenient).estimate(PricingFixtures.listing().build(), null,
                List.of(), references(3, 2019, "15000000"));

        assertEquals(PriceEstimateStatus.REFERENCE_BASED, estimate.status());
        assertEquals(0.0, FairPriceModel.coefficientOfVariation(new double[] {5, 5, 5}));
    }

    @Test
    void shouldPlaceThePriceBelowWithinOrAboveTheRange() {
        List<PricedComparable> comparables = sameCars(10, "14000000", "15000000", "16000000");

        assertEquals(PricePosition.BELOW, model.estimate(
                PricingFixtures.listing().price("11000000").build(), null, comparables, List.of()).position());
        assertEquals(PricePosition.WITHIN, model.estimate(
                PricingFixtures.listing().price("15000000").build(), null, comparables, List.of()).position());
        assertEquals(PricePosition.ABOVE, model.estimate(
                PricingFixtures.listing().price("19000000").build(), null, comparables, List.of()).position());
    }

    @Test
    void shouldCenterOnTheMedianAndKeepTheRangeAroundIt() {
        FairPriceEstimate estimate = model.estimate(PricingFixtures.listing().build(), null,
                sameCars(9, "14000000", "15000000", "16000000"), List.of());

        assertEquals(PriceEstimateStatus.ESTIMATED, estimate.status());
        assertEquals(0, new BigDecimal("15000000").compareTo(estimate.center()));
        assertTrue(estimate.low().compareTo(estimate.center()) < 0);
        assertTrue(estimate.high().compareTo(estimate.center()) > 0);
    }

    @Test
    void shouldRaiseTheConfidenceWithMoreAndCloserComparables() {
        MarketListing subject = PricingFixtures.listing().build();
        FairPriceEstimate few = model.estimate(subject, null, sameCars(5, "12000000", "18000000"), List.of());
        FairPriceEstimate many = model.estimate(subject, null, sameCars(20, "14900000", "15100000"), List.of());

        assertTrue(many.confidence().compareTo(few.confidence()) > 0);
        assertEquals(ConfidenceLevel.HIGH, many.confidenceLevel());
    }

    @Test
    void shouldAdjustByMileageYearAndEquipment() {
        assertTrue(model.mileageFactor(100000, 50000) > 1.0, "more km on the comparable: the listing is worth more");
        assertTrue(model.mileageFactor(20000, 50000) < 1.0);
        assertTrue(model.yearFactor(2018, 2020) > 1.0, "a newer listing is worth more");
        assertTrue(model.featureFactor(2, 6) > 1.0, "more declared equipment is worth more");
        assertEquals(1.0, model.mileageFactor(null, 50000));
        assertEquals(1.5, model.yearFactor(1950, 2100), "each multiplier is clamped to the ceiling");
    }

    @Test
    void shouldDiscountDamagesWithACapAndIgnoreUnknownDamages() {
        assertEquals(0.0, model.damageDiscount(null));
        assertEquals(0.0, model.damageDiscount(DamageSummary.NONE));
        assertEquals(0.02, model.damageDiscount(new DamageSummary(0, 1, 0, 0)), 0.000001);
        assertEquals(0.35, model.damageDiscount(new DamageSummary(0, 0, 0, 10)), 0.000001);

        MarketListing subject = PricingFixtures.listing().build();
        List<PricedComparable> comparables = sameCars(10, "15000000");
        FairPriceEstimate clean = model.estimate(subject, DamageSummary.NONE, comparables, List.of());
        FairPriceEstimate damaged = model.estimate(subject, new DamageSummary(0, 0, 1, 0), comparables, List.of());
        assertTrue(damaged.center().compareTo(clean.center()) < 0);
        assertTrue(damaged.factors().stream().anyMatch(f -> f.code() == PriceFactorCode.DAMAGE));
        FairPriceEstimate unknown = model.estimate(subject, null, comparables, List.of());
        assertTrue(unknown.factors().stream().anyMatch(f -> f.code() == PriceFactorCode.DAMAGE_UNKNOWN));
    }

    @Test
    void shouldLowerTheWeightOfReferencePricesAsOwnComparablesGrow() {
        assertEquals(0.0, model.referenceWeight(10, 0));
        assertEquals(1.0, model.referenceWeight(0, 2));
        assertTrue(model.referenceWeight(20, 2) < model.referenceWeight(5, 2));
        assertEquals(5.0 / 10.0, model.referenceWeight(5, 1), 0.000001);
    }

    @Test
    void shouldUseTheLastPublishedPriceOfSoldListingsAndSayIt() {
        List<PricedComparable> comparables = new ArrayList<>(sameCars(5, "15000000"));
        comparables.add(new PricedComparable(PricingFixtures.listing().status(MarketListing.SOLD)
                .price("14000000").build(), null));

        FairPriceEstimate estimate = model.estimate(PricingFixtures.listing().build(), null, comparables, List.of());

        assertEquals(1, estimate.soldComparables());
        assertTrue(estimate.factors().stream().anyMatch(f -> f.code() == PriceFactorCode.SOLD_LAST_PRICE));
    }

    @Test
    void shouldIgnoreComparablesInAnotherCurrencyAndTheListingItself() {
        MarketListing subject = PricingFixtures.listing().build();
        List<PricedComparable> comparables = new ArrayList<>(sameCars(5, "15000000"));
        comparables.add(new PricedComparable(PricingFixtures.listing().currency("USD").price("30000").build(), null));
        comparables.add(new PricedComparable(subject, null));

        FairPriceEstimate estimate = model.estimate(subject, null, comparables, List.of());

        assertEquals(5, estimate.ownComparables());
    }
}
