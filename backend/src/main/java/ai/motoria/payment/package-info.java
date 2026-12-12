/**
 * Charges of Motoria's own fees (add-cobros-motoria): a service with a direct cost for Motoria (the registry report,
 * an inspection) is delivered only once its charge is paid. The payment provider sits behind {@code PaymentGateway};
 * Motoria never sees card data (the payer pays on the provider's page) and stores no raw webhook payloads. Custody of
 * the sale price between buyer and seller is not here: it stays in F5 behind the owner gates 5.3 and D7.4.
 */
package ai.motoria.payment;
