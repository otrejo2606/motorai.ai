package ai.motoria.common.port;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Implemented by {@code notary} (add-inscripcion-notarios, design D6). The appointment and sale changes ask through this
 * port whether a notary can be offered on a date: ACTIVE, every required certification verified by an ADMIN and in force
 * on that date. It never exposes personal data.
 */
public interface NotaryAssignmentPort {

    /**
     * @param notaryUserId user id (Keycloak sub) of the notary
     */
    boolean isAssignable(UUID notaryUserId, LocalDate date);
}
