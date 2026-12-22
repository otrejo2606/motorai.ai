package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code listing}. Gives {@code inspection} what it needs to open an inspection of a listing: seller,
 * vehicle, declared mileage and the confirmed photo of each protocol slot.
 */
public interface ListingInspectionPort {

    Optional<ListingInspectionSnapshot> findForInspection(UUID listingId);

    /**
     * add-lectura-tive-dekra: the backoffice confirmed a TIVE card of DEKRA; the RTV of the listing becomes the
     * verified one ({@code current}: valid and favorable) and the seal is evaluated again.
     */
    default void recordVerifiedRtv(UUID listingId, boolean current) {
    }
}
