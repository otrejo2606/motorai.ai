package ai.motoria.payment.dto;

import java.util.Map;

/**
 * A form-POST checkout (add-pagos-cybersource D2): the browser posts {@code fields} to {@code action}. The fields are
 * signed by Motoria and contain no card data; the payer types the card only on the provider's page.
 */
public record CheckoutFormResponse(String action, String method, Map<String, String> fields) {
}
