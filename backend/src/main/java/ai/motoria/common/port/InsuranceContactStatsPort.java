package ai.motoria.common.port;

/**
 * Implemented by {@code coverage} (add-mi-garaje): how many «Solicitar contacto de …» requests to the insurance broker
 * came from an origin (for example {@code MI_GARAJE}), for the backoffice summary of «Mi Garaje».
 */
public interface InsuranceContactStatsPort {

    long countInsuranceContacts(String origin);
}
