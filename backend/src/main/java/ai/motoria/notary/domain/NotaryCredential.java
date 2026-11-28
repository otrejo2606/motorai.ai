package ai.motoria.notary.domain;

/**
 * Certifications an ADMIN verifies by hand (design D3): standing with the Colegio de Abogados y Abogadas de Costa Rica,
 * habilitation before the Direccion Nacional de Notariado, the BCCR digital signature certificate (only when the notary
 * declares one) and the professional liability policy.
 */
public enum NotaryCredential {
    BAR_STANDING,
    DNN_HABILITATION,
    DIGITAL_SIGNATURE,
    LIABILITY_POLICY
}
