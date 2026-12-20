package ai.motoria.omniabrain.integration;

import ai.motoria.common.port.ExternalChargePort.ChargeLink;
import ai.motoria.common.port.ExternalChargePort.ChargeOrder;
import ai.motoria.common.port.ExternalChargePort.RefundOrder;
import ai.motoria.common.port.OmniaBrainEventsPort.AttributionReport;
import ai.motoria.common.port.OmniaBrainEventsPort.ClaimTicketData;
import ai.motoria.common.port.OmniaBrainEventsPort.UsageReport;

import java.util.UUID;

/**
 * Operations Motoria asks of OmniaBrain (add-integracion-omniabrain, design D3 to D7). Charges are synchronous (the payer
 * needs the link now); everything else goes through the transactional outbox. Inbound events (charge paid, failed or
 * refunded, contract status, ticket status, reconciliation, confirmation of an event) arrive at the webhook and are
 * handled by {@link ai.motoria.omniabrain.service.InboundEventProcessor}.
 */
public interface OmniaBrainPort {

    /** Billable customer (design D8: only name, fiscal id, e-mail). */
    record Customer(UUID userId, String name, String email, String fiscalId) {
    }

    void upsertCustomer(Customer customer);

    /** One-off charge: returns OmniaBrain's charge id and the payment link. */
    ChargeLink requestCharge(ChargeOrder order);

    /** @return true when accepted; the credit note arrives with the «charge refunded» webhook */
    boolean refundCharge(RefundOrder order);

    void reportUsageEvent(UsageReport usage);

    void reportAttributionEvent(AttributionReport attribution);

    void openTicket(ClaimTicketData ticket);

    void updateTicket(ClaimTicketData ticket);
}
