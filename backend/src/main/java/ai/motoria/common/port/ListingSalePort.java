package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code listing} (add-citas-y-compraventa, design D1). The appointment module checks that a listing is
 * published and who sells it; the notary module copies the sale terms (who pays the transfer) into the transfer request.
 */
public interface ListingSalePort {

    Optional<ListingSaleSnapshot> findSale(UUID listingId);

    /**
     * @return true when the user owns the listing (seller); false when it does not exist or belongs to someone else
     */
    default boolean isSeller(UUID listingId, UUID userId) {
        return findSale(listingId).map(sale -> sale.sellerId().equals(userId)).orElse(false);
    }
}
