package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code user} (add-modulo-notarios D4): the identity of a party of a notarial transfer as the deed needs
 * it (name, type and number of the identity document, identity level). The number is decrypted only here; the caller
 * (notary module) asks only for the assigned notary and only while that party's consent to share their data with the
 * notary is in force (Ley 8968), and never writes it to logs.
 */
public interface NotarialIdentityPort {

    Optional<NotarialIdentity> findForDeed(UUID userId);

    /**
     * @param idType        NATIONAL_ID, RESIDENT_ID … or null when the profile has none
     * @param idNumber      the number in clear, or null when the profile has none
     * @param identityRank  1, 2 or 3 (LEVEL_2 or more is a verified identity)
     */
    record NotarialIdentity(UUID userId, String fullName, String idType, String idNumber, String idNumberLast4,
                            int identityRank) {
    }
}
