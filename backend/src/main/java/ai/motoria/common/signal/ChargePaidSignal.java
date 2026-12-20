package ai.motoria.common.signal;

import ai.motoria.common.domain.ChargePurpose;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * In-process CDI event fired in the transaction where a charge becomes PAID and its service starts
 * (add-integracion-omniabrain D4: billable usage of agencies). Observers run in the same transaction.
 */
public record ChargePaidSignal(UUID chargeId, ChargePurpose purpose, UUID referenceId, UUID payerId, BigDecimal amount,
                               String currency, Instant paidAt) {
}
