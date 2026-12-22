package ai.motoria.notary.domain;

/**
 * How the deed is signed (add-modulo-notarios D6). IN_PERSON before the notary at the scheduled appointment is the
 * default. DIGITAL (certified digital signature, GAUDI Móvil of the BCCR) stays behind a disabled flag until the
 * agreement with the BCCR exists and the Dirección Nacional de Notariado confirms which acts may be granted remotely.
 */
public enum SigningMode {
    IN_PERSON,
    DIGITAL
}
