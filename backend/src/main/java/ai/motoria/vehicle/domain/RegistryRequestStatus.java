package ai.motoria.vehicle.domain;

/**
 * AWAITING_PAYMENT until the fee is paid (add-cobros-motoria); PENDING is the backoffice queue.
 */
public enum RegistryRequestStatus {
    AWAITING_PAYMENT,
    PENDING,
    FULFILLED,
    CANCELLED
}
