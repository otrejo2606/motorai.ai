package ai.motoria.common.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code listing} for the promotion module (add-promocion-redes): what a featured placement, a share
 * preview or a social post needs from a listing, and the only write the promotion module may do on it.
 */
public interface ListingPromotionPort {

    Optional<ListingPromotionSnapshot> find(UUID listingId);

    /**
     * Extends the featured placement of the listing until {@code until}; never shortens it.
     */
    void featureUntil(UUID listingId, Instant until);
}
