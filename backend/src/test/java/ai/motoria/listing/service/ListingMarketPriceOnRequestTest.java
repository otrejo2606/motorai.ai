package ai.motoria.listing.service;

import ai.motoria.common.port.MarketListing;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.mapper.ListingMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * «Precio a consultar»: the price never leaves the module through the market snapshots (fair price, comparison,
 * alternatives, assistant), and the single rule of {@link Listing#priceFor(boolean)} keeps it for the owner.
 */
class ListingMarketPriceOnRequestTest {

    @Test
    void hiddenPriceShouldNotReachTheMarketReads() {
        Listing listing = bmw();
        listing.applySegment(true, false, true);
        ListingMarketPortAdapter adapter = new ListingMarketPortAdapter();
        adapter.listingMapper = new ListingMapper() {
        };

        MarketListing market = adapter.toMarket(listing);

        assertNull(market.price());
        assertNull(listing.publicPrice());
        assertEquals(new BigDecimal("10800000"), listing.priceFor(true));
    }

    @Test
    void publicPriceShouldStayAsBefore() {
        Listing listing = bmw();
        ListingMarketPortAdapter adapter = new ListingMarketPortAdapter();
        adapter.listingMapper = new ListingMapper() {
        };

        assertEquals(new BigDecimal("10800000"), adapter.toMarket(listing).price());
    }

    private static Listing bmw() {
        return Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "BMW X5", "Description",
                new BigDecimal("10800000"), "CRC", 20000);
    }
}
