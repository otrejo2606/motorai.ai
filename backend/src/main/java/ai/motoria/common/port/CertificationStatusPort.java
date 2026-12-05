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
}
