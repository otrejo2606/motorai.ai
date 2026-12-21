package ai.motoria.coverage.domain;

/**
 * Who answers for each product: an insurer (or SUGESE authorized channel), a warranty provider, a bank, or an insurance
 * broker (design D13) that advises the client and places the policy with the insurer it chooses.
 */
public enum PartnerType {
    INSURER,
    WARRANTY_PROVIDER,
    BANK,
    INSURANCE_BROKER
}
