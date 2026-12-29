/**
 * Facturero CR as a payment provider (add-pagos-facturero): one call creates the payment page (CyberSource, on
 * Facturero's side) and the electronic receipt that is issued once it is paid. Only for services Motoria sells as its
 * own (see {@link ai.motoria.payment.integration.facturero.FactureroSettings#ALLOWED}). Client contract:
 * docs/callbacks/CONTRATO.md of the facturero-cr-api repository.
 */
package ai.motoria.payment.integration.facturero;
