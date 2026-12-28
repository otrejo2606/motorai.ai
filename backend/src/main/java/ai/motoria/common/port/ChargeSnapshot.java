package ai.motoria.common.port;

import ai.motoria.common.domain.ChargePurpose;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Charge as other modules see it.
 *
 * @param status name of {@code ChargeStatus} of the payment module
 * @param checkoutUrl where the payer completes the payment while the charge is PENDING
 */
public record ChargeSnapshot(UUID id, ChargePurpose purpose, UUID referenceId, String status, BigDecimal amount,
                             String currency, String checkoutUrl, Instant expiresAt) {
}
