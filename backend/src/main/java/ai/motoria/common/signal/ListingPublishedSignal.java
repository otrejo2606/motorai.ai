package ai.motoria.common.signal;

import java.util.UUID;

/**
 * In-process CDI event fired in the transaction that publishes a listing (add-captacion-mercado D7/D8). Observers run
 * in the same transaction: the welcome placement and the referral reward commit with the publication or not at all.
 *
 * @param firstPublication the seller had never published a listing before
 */
public record ListingPublishedSignal(UUID listingId, UUID sellerId, boolean firstPublication) {
}
