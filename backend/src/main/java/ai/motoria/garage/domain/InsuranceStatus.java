package ai.motoria.garage.domain;

/**
 * Status of the insurance of a car (Plan maestro: «Solo se mostraría una póliza como vigente después de verificar las
 * fechas y el documento emitido»). DECLARED is what the owner typed; only the backoffice marks VERIFIED, with the policy
 * number and the dates checked against the issued document.
 */
public enum InsuranceStatus {
    DECLARED,
    VERIFIED
}
