package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code certification}. Lets {@code inspection} decide whether a report is public and show the
 * certificate in the review detail.
 */
public interface CertificationStatusPort {

    /**
     * The certificate issued for the inspection, whatever its status. Callers check {@link CertificationSnapshot#isActiveAt}.
     */
    Optional<CertificationSnapshot> findByInspection(UUID inspectionId);

    /**
     * The latest ACTIVE certificate of a listing (add-respaldo-aliados D11), if any. Callers still check
     * {@link CertificationSnapshot#isActiveAt}.
     */
    default Optional<CertificationSnapshot> findCurrentByListing(UUID listingId) {
        return Optional.empty();
    }
}
