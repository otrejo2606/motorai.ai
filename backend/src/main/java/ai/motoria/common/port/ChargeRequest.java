package ai.motoria.common.port;

import ai.motoria.common.domain.ChargePurpose;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * A charge another module asks the payment module to open. The amount always comes from the server configuration,
 * never from the client.
 *
 * @param description short text shown on the checkout page; no personal data
 */
public record ChargeRequest(ChargePurpose purpose, UUID referenceId, UUID payerId, BigDecimal amount, String currency,
                            String description) {
}
