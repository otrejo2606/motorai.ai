package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code vehiclereport}: whether the declared mileage of a listing is «por verificar» according to
 * confirmed facts (the technical review card an analyst confirmed, or the history of the vehicle in Motoria). It is a
 * datum to verify, never a statement about the vehicle or its seller.
 */
public interface MileageConsistencyPort {

    /** Prefix of the critical codes of the trust seal that come from this port. */
    String CODE_PREFIX = "MILEAGE_";

    /**
     * @return REVIEW_DECLARED_BELOW, REVIEW_ODOMETER_ORDER or HISTORY_INCONSISTENCY; empty when nothing asks to verify
     *         the mileage (or the listing does not exist)
     */
    Optional<String> openInconsistency(UUID listingId);
}
