package ai.motoria.ai.service;

import ai.motoria.ai.domain.PriceEstimateStatus;
import ai.motoria.common.port.MarketListing;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Audit finding 5: the comparables of the fair price in the currency of the listing. */
class ComparableCurrencyTest {

    private static final BigDecimal RATE = new BigDecimal("500");

    @Test
    void aComparableInDollarsIsReadInColonesForAListingInColones() {
        MarketListing dollars = PricingFixtures.listing().price("30000").currency("USD").build();

        MarketListing converted = ComparableCurrency.convert(dollars, "CRC", RATE);

        assertEquals(new BigDecimal("15000000.00"), converted.price());
        assertEquals("CRC", converted.currency());
        assertEquals(dollars.id(), converted.id());
        assertEquals(dollars.mileage(), converted.mileage());
    }

    @Test
    void aComparableInColonesIsReadInDollarsForAListingInDollars() {
        MarketListing colones = PricingFixtures.listing().price("15000000").currency("CRC").build();

        MarketListing converted = ComparableCurrency.convert(colones, "USD", RATE);

        assertEquals(new BigDecimal("30000.00"), converted.price());
        assertEquals("USD", converted.currency());
    }

    @Test
    void theSameCurrencyOrAMissingRateLeavesTheComparableAsItIs() {
        MarketListing colones = PricingFixtures.listing().build();
        MarketListing dollars = PricingFixtures.listing().price("30000").currency("USD").build();

        assertSame(colones, ComparableCurrency.convert(colones, "CRC", RATE));
        assertSame(dollars, ComparableCurrency.convert(dollars, "CRC", null));
        assertSame(dollars, ComparableCurrency.convert(dollars, "CRC", BigDecimal.ZERO));
        assertEquals(List.of(), ComparableCurrency.convert((List<MarketListing>) null, "CRC", RATE));
    }

    @Test
    void theModelCountsTheComparablesOfBothCurrenciesOnceConverted() {
        PricingParameters parameters = PricingParameters.defaults();
        MarketListing subject = PricingFixtures.listing().price("15000000").build();
        List<MarketListing> market = new ArrayList<>();
        for (int index = 0; index < parameters.minComparables(); index++) {
            // Half of the market publishes in dollars: the same value as the listings in colones.
            market.add(index % 2 == 0
                    ? PricingFixtures.listing().price("30000").currency("USD").build()
                    : PricingFixtures.listing().price("15000000").build());
        }
        FairPriceModel model = new FairPriceModel(parameters);

        FairPriceEstimate before = model.estimate(subject, null, priced(market), List.of());
        FairPriceEstimate after = model.estimate(subject, null,
                priced(ComparableCurrency.convert(market, subject.currency(), RATE)), List.of());

        // Without the conversion the dollar listings were left out and the sample was not enough.
        assertNotEquals(PriceEstimateStatus.ESTIMATED, before.status());
        assertEquals(PriceEstimateStatus.ESTIMATED, after.status());
        assertEquals(parameters.minComparables(), after.ownComparables());
        assertEquals(0, new BigDecimal("15000000").compareTo(after.center().setScale(0, java.math.RoundingMode.HALF_UP)));
    }

    private static List<PricedComparable> priced(List<MarketListing> listings) {
        return listings.stream().map(listing -> new PricedComparable(listing, null)).toList();
    }
}
