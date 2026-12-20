package ai.motoria.common.port;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Charge events that arrive signed from OmniaBrain (or that an operator records by hand in manual mode), implemented
 * by the payment module. Each call runs in the caller's transaction.
 */
public interface ExternalChargeConfirmationPort {

    enum Kind { PAID, FAILED, REFUNDED }

    /**
     * @param eventId    OmniaBrain's event id (idempotency of the provider event)
     * @param invoiceKey electronic invoice key (PAID) or credit note key (REFUNDED)
     * @param documentUrl link to that document
     */
    record ChargeEvent(String eventId, Kind kind, UUID chargeId, String externalChargeId, BigDecimal amount,
                       String currency, String invoiceKey, String documentUrl) {
    }

    /**
     * @return the outcome name (PAID, FAILED, REFUNDED, IGNORED, ...)
     * @throws IllegalStateException if the charge cannot take that transition (the webhook is rejected)
     * @throws java.util.NoSuchElementException if the charge does not exist or is not an OmniaBrain charge
     */
    String apply(ChargeEvent event);
}
