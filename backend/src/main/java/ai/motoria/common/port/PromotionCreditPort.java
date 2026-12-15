package ai.motoria.common.port;

import java.util.UUID;

/** Implemented by {@code promotion} (add-captacion-mercado D7): how many referral rewards a person earned. */
public interface PromotionCreditPort {

    long referralRewards(UUID userId);
}
