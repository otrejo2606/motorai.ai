package ai.motoria.financing.domain;

/**
 * Reference a rate moves with after its fixed period (add-comparador-credito): the Costa Rican «tasa básica pasiva»,
 * the US prime rate, SOFR, or another one the bank names in its notes (then the comparison cannot estimate it).
 */
public enum ReferenceRateCode {
    TBP,
    PRIME,
    SOFR,
    OTHER
}
