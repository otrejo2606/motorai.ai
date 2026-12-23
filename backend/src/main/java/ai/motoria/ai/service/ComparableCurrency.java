package ai.motoria.ai.service;

import ai.motoria.common.port.MarketListing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Comparables of the fair price in the currency of the listing (audit finding 5). Listings are published in colones
 * or in dollars; before, the comparables of the other currency were left out, so the same model had two separate
 * markets. Each comparable of the other currency is converted with the reference rate in force (the one of today,
 * also for a listing sold some weeks ago: the estimate is an approximation and says so). Pure.
 */
final class ComparableCurrency {

    static final String CRC = "CRC";
    static final String USD = "USD";

    private ComparableCurrency() {
    }

    /**
     * @param target           currency of the listing being priced
     * @param colonesPerDollar reference rate; without a positive rate the comparables of the other currency are
     *                         returned as they are (the model then leaves them out, as before)
     */
    static List<MarketListing> convert(List<MarketListing> comparables, String target, BigDecimal colonesPerDollar) {
        if (comparables == null || comparables.isEmpty() || target == null) {
            return comparables == null ? List.of() : comparables;
        }
        return comparables.stream().map(comparable -> convert(comparable, target, colonesPerDollar)).toList();
    }

    static MarketListing convert(MarketListing listing, String target, BigDecimal colonesPerDollar) {
        if (listing == null || listing.price() == null || listing.currency() == null
                || target.equals(listing.currency()) || colonesPerDollar == null || colonesPerDollar.signum() <= 0) {
            return listing;
        }
        if (USD.equals(listing.currency()) && CRC.equals(target)) {
            return listing.withPrice(listing.price().multiply(colonesPerDollar).setScale(2, RoundingMode.HALF_UP), CRC);
        }
        if (CRC.equals(listing.currency()) && USD.equals(target)) {
            return listing.withPrice(listing.price().divide(colonesPerDollar, 2, RoundingMode.HALF_UP), USD);
        }
        return listing;
    }
}
