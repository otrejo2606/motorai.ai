package ai.motoria.highend.service;

import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.port.UserIdentityPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/** A verified buyer has a checked identity document with liveness (LEVEL_2 or more). */
@ApplicationScoped
public class BuyerGuard {

    public static final int VERIFIED_RANK = 2;

    @Inject
    UserIdentityPort identities;

    public boolean verified(UUID userId) {
        return identities.findIdentity(userId).map(identity -> identity.identityRank() >= VERIFIED_RANK).orElse(false);
    }

    public void requireVerified(UUID userId) {
        if (!verified(userId)) {
            throw new ForbiddenOperationException(
                    ai.motoria.highend.exception.HighEndErrorCodes.HIGH_END_VERIFIED_BUYERS_ONLY,
                    "Verify your identity first");
        }
    }
}
