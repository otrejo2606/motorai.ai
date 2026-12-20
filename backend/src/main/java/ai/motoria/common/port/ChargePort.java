package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Charges of Motoria's own fees (add-cobros-motoria), implemented by the payment module.
 */
public interface ChargePort {

    /**
     * Whether a payment provider is configured. Without one, a service with a configured fee cannot be requested.
     */
    boolean available();

    /**
     * Opens a PENDING charge and its checkout in the caller's transaction: if the provider fails, the whole request is
     * rolled back and nothing is left half-created.
     */
    ChargeSnapshot open(ChargeRequest request);

    Optional<ChargeSnapshot> find(UUID chargeId);

    /**
     * Gives back a PAID charge whose service cannot be delivered (add-orden-verificacion). The charge goes through
     * REFUND_PENDING and the payment module retries until the provider accepts; the service module is not called.
     */
    ChargeSnapshot refundPaid(UUID chargeId, String reason);
}
