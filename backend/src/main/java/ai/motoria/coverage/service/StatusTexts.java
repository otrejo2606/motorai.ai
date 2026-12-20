package ai.motoria.coverage.service;

import ai.motoria.coverage.domain.ClaimStatus;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.RequestStatus;

/**
 * Spanish texts of the notices (the portal translates the statuses itself). Each product says its own status: a quote
 * is never «asegurado».
 */
final class StatusTexts {

    private StatusTexts() {
    }

    static String product(CoverageProduct product) {
        return switch (product) {
            case INSURANCE -> "seguro";
            case WARRANTY -> "garantía";
            case FINANCING -> "financiamiento";
        };
    }

    static String request(CoverageProduct product, RequestStatus status) {
        return switch (status) {
            case REQUESTED -> "Solicitud registrada";
            case SENT -> product == CoverageProduct.FINANCING ? "Solicitud enviada al banco" : "Solicitud enviada al aliado";
            case QUOTED -> "Cotización recibida";
            case ACCEPTED -> "Oferta aceptada, esperando la emisión";
            case ISSUED -> "Póliza emitida";
            case ELIGIBILITY_CHECK -> "En revisión de elegibilidad";
            case OFFERED -> "Plan de garantía disponible";
            case ACTIVE -> "Garantía activa";
            case IN_REVIEW -> "En estudio del banco";
            case PREAPPROVED -> "Crédito preaprobado";
            case DISBURSED -> "Crédito desembolsado";
            case DECLINED_BY_PARTNER -> "El aliado no aceptó la solicitud";
            case DECLINED_BY_BUYER -> "Usted desistió de la solicitud";
            case EXPIRED -> "La solicitud venció";
            case CANCELLED -> "Solicitud anulada";
        };
    }

    static String claim(ClaimStatus status) {
        return switch (status) {
            case REPORTED -> "Reporte recibido";
            case IN_REVIEW -> "En revisión";
            case DIAGNOSIS -> "En diagnóstico en el taller";
            case QUOTED -> "Presupuesto del taller recibido";
            case AUTHORIZED -> "Reparación autorizada";
            case PARTIALLY_AUTHORIZED -> "Reparación autorizada en parte";
            case REJECTED -> "Reclamo rechazado";
            case IN_REPAIR -> "En reparación";
            case REPAIRED -> "Reparación terminada";
            case PAID -> "Pago al taller realizado";
            case CLOSED -> "Caso cerrado";
        };
    }
}
