package ai.motoria.common.port;

import ai.motoria.common.domain.ChargePurpose;

import java.util.UUID;

/**
 * Implemented by each module that sells a service (add-cobros-motoria): the payment module calls it, in its own
 * transaction, when the charge of one of its references is paid or closed without payment.
 */
public interface PaidServicePort {

    ChargePurpose purpose();

    /**
     * The charge was paid: start the service.
     *
     * @return false if the reference can no longer use the service (for example it was cancelled meanwhile); the
     *         payment module then refunds the charge
     */
    boolean onPaid(UUID referenceId, UUID chargeId);

    /**
     * The charge expired or failed: release whatever the reference was holding.
     */
    void onUnpaid(UUID referenceId, UUID chargeId);
}
