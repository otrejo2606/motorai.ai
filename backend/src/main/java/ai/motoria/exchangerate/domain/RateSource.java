package ai.motoria.exchangerate.domain;

/**
 * Where a daily rate comes from (add-tipo-cambio-bccr). BCCR: the reference rate published by the Banco Central de
 * Costa Rica; MANUAL: typed by the backoffice when the BCCR is not reachable; DEMO: example data of the demo seed,
 * never presented as a real BCCR rate.
 */
public enum RateSource {
    BCCR,
    MANUAL,
    DEMO
}
