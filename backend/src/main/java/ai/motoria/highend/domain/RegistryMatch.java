package ai.motoria.highend.domain;

/** Chassis and VIN against the National Registry: declared by the seller until the backoffice checks them. */
public enum RegistryMatch {
    DECLARED,
    MATCHES,
    MISMATCH
}
