package ai.motoria.common.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Rights of an agency according to its contract in OmniaBrain (add-integracion-omniabrain, design D2), implemented by
 * the omniabrain module. Empty when the integration is disabled or the agency has no registered contract: nothing is
 * restricted then.
 */
public interface AgencyEntitlementPort {

    Optional<Entitlement> find(UUID dealerId);

    /**
     * @param status       ACTIVE, SUSPENDED or ENDED
     * @param maxListings  listings the plan allows at once (null: no limit)
     */
    record Entitlement(String contractRef, String status, String plan, Integer maxListings, Instant periodEnd) {

        /** A suspended or ended agency publishes nothing new; its current listings stay (design D2). */
        public boolean canPublishNew() {
            return "ACTIVE".equals(status);
        }

        public boolean withinLimit(long activeListings) {
            return maxListings == null || activeListings < maxListings;
        }
    }
}
