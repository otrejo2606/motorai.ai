package ai.motoria.listing.mapper;

import ai.motoria.listing.domain.Listing;

import java.math.BigDecimal;

/** Test access to the package-private helpers of {@link ListingMapper}. */
public final class ListingMapperAccess {

    private ListingMapperAccess() {
    }

    public static BigDecimal publicPrice(Listing listing) {
        return ListingMapper.publicPrice(listing);
    }
}
