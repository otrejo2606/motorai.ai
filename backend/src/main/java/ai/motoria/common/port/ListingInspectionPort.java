package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code listing}. Gives {@code inspection} what it needs to open an inspection of a listing: seller,
 * vehicle, declared mileage and the confirmed photo of each protocol slot.
 */
public interface ListingInspectionPort {

    Optional<ListingInspectionSnapshot> findForInspection(UUID listingId);
}
