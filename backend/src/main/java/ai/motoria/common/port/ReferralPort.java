package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/** Implemented by {@code user} (add-captacion-mercado D7): who invited a person, for the referral reward. */
public interface ReferralPort {

    Optional<UUID> referrerOf(UUID userId);
}
