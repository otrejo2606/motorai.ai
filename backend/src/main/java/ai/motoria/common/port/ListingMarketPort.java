package ai.motoria.common.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code listing} (add-comparador-precio, design D2). Read only: the {@code ai} module computes the fair
 * price, the comparables, the side-by-side comparison and the buyer recommendation from these snapshots and never
 * writes listings.
 */
public interface ListingMarketPort {

    /**
     * A PUBLISHED or SOLD listing; empty for any other status or when it does not exist.
     */
    Optional<MarketListing> findListing(UUID listingId);

    /**
     * PUBLISHED listings among these ids, in the order of {@code ids}; the others are left out.
     */
    List<MarketListing> findPublished(List<UUID> ids);

    /**
     * PUBLISHED listings (and SOLD ones when {@link MarketQuery#includeSold()}) that match, newest publication first.
     */
    List<MarketListing> search(MarketQuery query);
}
