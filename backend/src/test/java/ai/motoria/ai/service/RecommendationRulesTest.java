package ai.motoria.ai.service;

import ai.motoria.ai.domain.BuyerPriority;
import ai.motoria.ai.domain.BuyerUsage;
import ai.motoria.ai.domain.ConfidenceLevel;
import ai.motoria.ai.domain.PricePosition;
import ai.motoria.ai.domain.RecommendationReason;
import ai.motoria.common.port.DamageSummary;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.MarketQuery;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rules of the buyer assistant (add-comparador-precio, design D7): order and reasons come only from the rules, and a
 * sponsored listing is never lifted.
 */
class RecommendationRulesTest {

    private static final int YEAR = 2026;

    private final RecommendationRules rules = new RecommendationRules(RecommendationParameters.defaults());

    private static BuyerProfile buyer(BuyerUsage usage, Set<BuyerPriority> priorities, List<String> features) {
        return new BuyerProfile(new BigDecimal("20000000"), null, "CRC", usage, priorities, null, null, null, features,
                null, null, "es");
    }

    @Test
    void candidateQueryShouldApplyTheBudgetAndTheHardPreferences() {
        BuyerProfile profile = new BuyerProfile(new BigDecimal("20000000"), new BigDecimal("5000000"), "CRC",
                BuyerUsage.CITY, Set.of(), List.of("SUV"), List.of("HYBRID"), List.of(), List.of(), 2018, 90000, "es");

        MarketQuery query = rules.candidateQuery(profile, "CR");

        assertEquals(0, new BigDecimal("20000000").compareTo(query.maxPrice()));
        assertEquals(0, new BigDecimal("5000000").compareTo(query.minPrice()));
        assertEquals(List.of("SUV"), query.bodyTypes());
        assertEquals(List.of("HYBRID"), query.fuels());
        assertEquals(2018, query.yearFrom());
        assertEquals(90000, query.maxMileage());
        assertFalse(query.includeSold());
        assertEquals(20, query.limit());
    }

    @Test
    void shouldPreferAFairPriceCertifiedListingAndExplainWithCodes() {
        UUID inspection = UUID.randomUUID();
        MarketListing good = PricingFixtures.listing().year(2024).mileage(20000).price("15000000")
                .certified("GOLD", 2, inspection).trustLevel("REGISTRY_VERIFIED").build();
        MarketListing expensive = PricingFixtures.listing().year(2014).mileage(250000).price("19000000").build();
        Map<UUID, FairPriceEstimate> estimates = Map.of(
                good.id(), PricingFixtures.estimate(PricePosition.BELOW, ConfidenceLevel.HIGH),
                expensive.id(), PricingFixtures.estimate(PricePosition.ABOVE, ConfidenceLevel.HIGH));

        List<RankedRecommendation> ranked = rules.rank(buyer(BuyerUsage.MIXED, Set.of(), List.of()),
                List.of(expensive, good), estimates, Map.of(inspection, DamageSummary.NONE), YEAR);

        assertEquals(good, ranked.get(0).listing());
        assertEquals(1, ranked.get(0).rank());
        assertTrue(ranked.get(0).pros().contains(RecommendationReason.PRICE_BELOW_RANGE));
        assertTrue(ranked.get(0).pros().contains(RecommendationReason.CERTIFIED));
        assertTrue(ranked.get(0).pros().contains(RecommendationReason.NO_DAMAGES_REPORTED));
        assertTrue(ranked.get(1).cons().contains(RecommendationReason.PRICE_ABOVE_RANGE));
        assertTrue(ranked.get(1).cons().contains(RecommendationReason.NOT_INSPECTED));
    }

    @Test
    void shouldNotLiftASponsoredListing() {
        MarketListing plain = PricingFixtures.listing().price("15000000").build();
        MarketListing sponsored = PricingFixtures.listing().price("15000000").sponsored(true).build();
        Map<UUID, FairPriceEstimate> estimates = Map.of(
                plain.id(), PricingFixtures.estimate(PricePosition.WITHIN, ConfidenceLevel.HIGH),
                sponsored.id(), PricingFixtures.estimate(PricePosition.ABOVE, ConfidenceLevel.HIGH));

        List<RankedRecommendation> ranked = rules.rank(buyer(BuyerUsage.MIXED, Set.of(), List.of()),
                List.of(sponsored, plain), estimates, Map.of(), YEAR);

        assertEquals(plain, ranked.get(0).listing());
        assertTrue(ranked.get(1).sponsored(), "the sponsored listing keeps its label");
    }

    @Test
    void orderShouldNotDependOnTheSponsoredFlag() {
        List<MarketListing> plain = new ArrayList<>();
        List<MarketListing> flagged = new ArrayList<>();
        Map<UUID, FairPriceEstimate> estimates = new java.util.HashMap<>();
        PricePosition[] positions = {PricePosition.ABOVE, PricePosition.WITHIN, PricePosition.BELOW};
        for (int index = 0; index < 6; index++) {
            UUID id = UUID.randomUUID();
            PricingFixtures.Builder builder = PricingFixtures.listing().id(id).year(2015 + index)
                    .mileage(30000 + index * 15000).price(String.valueOf(12000000 + index * 500000));
            plain.add(builder.sponsored(false).build());
            flagged.add(builder.sponsored(index % 2 == 0).build());
            estimates.put(id, PricingFixtures.estimate(positions[index % 3], ConfidenceLevel.MEDIUM));
        }
        BuyerProfile profile = buyer(BuyerUsage.FAMILY, Set.of(BuyerPriority.FAIR_PRICE), List.of());

        List<UUID> plainOrder = rules.rank(profile, plain, estimates, Map.of(), YEAR).stream()
                .map(recommendation -> recommendation.listing().id()).toList();
        List<UUID> flaggedOrder = rules.rank(profile, flagged, estimates, Map.of(), YEAR).stream()
                .map(recommendation -> recommendation.listing().id()).toList();

        assertEquals(plainOrder, flaggedOrder);
    }

    @Test
    void shouldLeaveOutListingsAboveTheBudgetOrInAnotherCurrencyAndKeepTheLimit() {
        List<MarketListing> candidates = new ArrayList<>();
        for (int index = 0; index < 8; index++) {
            candidates.add(PricingFixtures.listing().price(String.valueOf(10000000 + index * 100000)).build());
        }
        MarketListing overBudget = PricingFixtures.listing().price("25000000").build();
        MarketListing dollars = PricingFixtures.listing().currency("USD").price("20000").build();
        candidates.add(overBudget);
        candidates.add(dollars);

        List<RankedRecommendation> ranked = rules.rank(buyer(null, Set.of(), List.of()), candidates, Map.of(),
                Map.of(), YEAR);

        assertEquals(5, ranked.size());
        assertTrue(ranked.stream().noneMatch(r -> r.listing() == overBudget || r.listing() == dollars));
        assertTrue(ranked.get(0).cons().contains(RecommendationReason.NO_FAIR_PRICE));
    }

    @Test
    void priorityAndWantedEquipmentShouldChangeTheOrder() {
        MarketListing equipped = PricingFixtures.listing().price("15000000").features(List.of("SUNROOF", "CAMERA"))
                .build();
        MarketListing bare = PricingFixtures.listing().price("14900000").build();

        List<RankedRecommendation> ranked = rules.rank(
                buyer(BuyerUsage.MIXED, Set.of(BuyerPriority.EQUIPMENT), List.of("SUNROOF", "CAMERA")),
                List.of(bare, equipped), Map.of(), Map.of(), YEAR);

        assertEquals(equipped, ranked.get(0).listing());
        assertTrue(ranked.get(0).pros().contains(RecommendationReason.EQUIPMENT_MATCH));
        assertTrue(ranked.get(1).cons().contains(RecommendationReason.MISSING_FEATURES));
    }

    @Test
    void usageFitShouldFollowBodyTypeSeatsAndDrivetrain() {
        assertEquals(RecommendationRules.UsageFit.MATCH, RecommendationRules.usageFit(BuyerUsage.FAMILY,
                PricingFixtures.listing().bodyType("SUV").seats(7).build()));
        assertEquals(RecommendationRules.UsageFit.MISMATCH, RecommendationRules.usageFit(BuyerUsage.FAMILY,
                PricingFixtures.listing().bodyType("COUPE").seats(2).build()));
        assertEquals(RecommendationRules.UsageFit.UNKNOWN, RecommendationRules.usageFit(null,
                PricingFixtures.listing().build()));
    }

    @Test
    void anRvFitsTheRoadTripButNotTheCityNorTheCargo() {
        // add-casas-rodantes
        assertEquals(RecommendationRules.UsageFit.MATCH, RecommendationRules.usageFit(BuyerUsage.HIGHWAY,
                PricingFixtures.listing().bodyType("MOTORHOME").build()));
        assertEquals(RecommendationRules.UsageFit.MISMATCH, RecommendationRules.usageFit(BuyerUsage.CITY,
                PricingFixtures.listing().bodyType("CARAVAN").build()));
        assertEquals(RecommendationRules.UsageFit.MISMATCH, RecommendationRules.usageFit(BuyerUsage.WORK_CARGO,
                PricingFixtures.listing().bodyType("CAMPER_VAN").build()));
    }
}
