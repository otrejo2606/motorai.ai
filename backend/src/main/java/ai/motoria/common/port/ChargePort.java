package ai.motoria.common.port;

import ai.motoria.common.domain.ChargePurpose;

import java.math.BigDecimal;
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

    /** Whether charges of this purpose can be opened: a purpose may have its own provider (add-pagos-facturero). */
    boolean available(ChargePurpose purpose);

    /**
     * Opens a PENDING charge and its checkout in the caller's transaction: if the provider fails, the whole request is
     * rolled back and nothing is left half-created.
     */
    ChargeSnapshot open(ChargeRequest request);

    Optional<ChargeSnapshot> find(UUID chargeId);

    /**
     * Gives back a PAID charge whose service cannot be delivered (add-orden-verificacion). The charge goes through
     * REFUND_PENDING; the provider is called after the caller's transaction commits and the payment module retries
     * until it accepts (the snapshot returned still says REFUND_PENDING). The service module is not called.
     * <p>
     * When another refund of the charge is in course, this one is queued behind it. A refusal (unknown charge, nothing
     * left to refund) is a {@code MotoriaException} that does NOT mark the caller's transaction for rollback: a caller
     * that catches it keeps its own changes.
     */
    ChargeSnapshot refundPaid(UUID chargeId, String reason);

    /**
     * Gives back part of a PAID charge (or more of a charge refunded in part), at most what was not refunded yet. Same
     * retries as {@link #refundPaid(UUID, String)}.
     */
    ChargeSnapshot refundPaid(UUID chargeId, BigDecimal amount, String reason);

    /**
     * The service module closed the reference of a PENDING charge: the charge stops taking payments (EXPIRED) without
     * calling the module back; a payment that still arrives is refunded as a late payment. No-op for other states.
     */
    void closePending(UUID chargeId);
}
