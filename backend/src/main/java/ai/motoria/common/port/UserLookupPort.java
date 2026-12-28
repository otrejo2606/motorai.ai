package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code user} (add-estudio-crediticio D1). Lets an administrator name a person by the e-mail of their
 * profile, and lets other modules check a consent the person gave, without reading the user tables.
 */
public interface UserLookupPort {

    /** Consents another module may check. Same names as the user module's consent types. */
    enum SharedConsent {
        SHARE_BANK
    }

    Optional<UUID> findUserIdByEmail(String email);

    /**
     * add-whatsapp-asistente: the account whose profile phone has these last 8 digits, only when exactly one account
     * matches (an ambiguous number links nothing).
     */
    Optional<UUID> findUserIdByPhone(String phone);

    boolean hasGranted(UUID userId, SharedConsent consent);
}
