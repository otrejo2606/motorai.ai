package ai.motoria.ai.service;

import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.MarketQuery;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Comparables of the fair price and alternatives of the listing detail (add-comparador-precio, design D6).
 */
class ComparableRulesTest {

    private final ComparableRules rules = new ComparableRules(PricingParameters.defaults());

    @Test
    void pricingQueryShouldAskForTheSameBrandAndModelAroundTheYearIncludingSold() {
        MarketListing subject = PricingFixtures.listing().year(2020).build();

        MarketQuery query = rules.pricingQuery(subject);

        assertEquals("Toyota", query.brand());
        assertEquals("RAV4", query.model());
        assertEquals(2018, query.yearFrom());
        assertEquals(2022, query.yearTo());
        assertEquals(subject.id(), query.excludeId());
        // Audit finding 5: any currency; the service converts the comparables to the currency of the listing.
        assertEquals(null, query.currency());
        assertTrue(query.includeSold());
        assertEquals(365, query.publishedWithinDays());
    }

    @Test
    void alternativesCriteriaShouldBeVisibleAndFollowTheParameters() {
        MarketListing subject = PricingFixtures.listing().price("10000000").year(2020).mileage(50000).build();

        ComparableRules.Criteria criteria = rules.alternativesCriteria(subject);

        assertEquals(0, new BigDecimal("8000000").compareTo(criteria.minPrice()));
        assertEquals(0, new BigDecimal("12000000").compareTo(criteria.maxPrice()));
        assertEquals(2018, criteria.yearFrom());
        assertEquals(2022, criteria.yearTo());
        assertEquals(10000, criteria.minMileage());
        assertEquals(90000, criteria.maxMileage());
        assertEquals("SUV", criteria.bodyType());
        assertEquals(6, criteria.limit());
        MarketQuery query = rules.alternativesQuery(subject, criteria);
        assertFalse(query.includeSold(), "alternatives are only published listings");
        assertEquals(List.of("SUV"), query.bodyTypes());
    }

    @Test
    void alternativesShouldBeTheClosestUpToTheLimitWithoutTheListingItself() {
        MarketListing subject = PricingFixtures.listing().price("10000000").build();
        List<MarketListing> candidates = new ArrayList<>();
        candidates.add(subject);
        for (int index = 0; index < 8; index++) {
            candidates.add(PricingFixtures.listing().price(String.valueOf(10000000 + index * 200000)).build());
        }
        MarketListing far = PricingFixtures.listing().brand("Kia").model("Sportage").price("11900000").build();
        candidates.add(far);

        List<MarketListing> ranked = rules.rankAlternatives(subject, candidates, rules.alternativesCriteria(subject));

        assertEquals(6, ranked.size());
        assertFalse(ranked.contains(subject));
        assertFalse(ranked.contains(far));
        assertEquals(0, new BigDecimal("10000000").compareTo(ranked.get(0).price()));
    }

    @Test
    void alternativesShouldNotDependOnSponsorship() {
        MarketListing subject = PricingFixtures.listing().price("10000000").build();
        MarketListing close = PricingFixtures.listing().price("10100000").build();
        MarketListing sponsoredFar = PricingFixtures.listing().price("11500000").sponsored(true).build();

        List<MarketListing> ranked = rules.rankAlternatives(subject, List.of(sponsoredFar, close),
                rules.alternativesCriteria(subject));

        assertEquals(List.of(close, sponsoredFar), ranked);
    }
}
