package ai.motoria.vehicle.domain;

/**
 * Origin of a stored fiscal value (add-valor-fiscal-estadisticas, D2).
 */
public enum FiscalValueSource {
    /** Configurable field of the Credid vehicle report. */
    CREDID,
    /** Confirmed by the notary in the terms of the transfer file. */
    NOTARY,
    /** Fictitious value of the demo seed. */
    DEMO
}
