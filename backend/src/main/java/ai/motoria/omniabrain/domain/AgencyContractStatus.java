package ai.motoria.omniabrain.domain;

/**
 * Status of an agency contract as OmniaBrain reports it (design D2). ACTIVE and SUSPENDED alternate (non-payment and
 * payment); ENDED is final for that contract: only a new contract reference activates the agency again.
 */
public enum AgencyContractStatus {
    ACTIVE,
    SUSPENDED,
    ENDED
}
