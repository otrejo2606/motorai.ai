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

    /**
     * Published listings with a cover photo for a weekly roundup (add-captacion-mercado D9), newest first.
     *
     * @param theme       CERTIFIED_WEEK (valid certificate), UNDER_BUDGET (price at most {@code maxPrice} in
     *                    {@code currency}) or NEW_THIS_WEEK (published in the last 7 days)
     */
    java.util.List<UUID> roundupCandidates(String theme, java.math.BigDecimal maxPrice, String currency, int limit);
}
