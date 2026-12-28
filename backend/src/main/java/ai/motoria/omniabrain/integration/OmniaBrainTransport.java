package ai.motoria.omniabrain.integration;

import ai.motoria.common.port.ExternalChargePort.ChargeLink;
import ai.motoria.common.port.ExternalChargePort.ChargeOrder;
import ai.motoria.common.port.ExternalChargePort.RefundOrder;

import java.time.Instant;
import java.util.UUID;

/**
 * Adapter that talks to OmniaBrain (selected by {@code motoria.omniabrain.adapter}): {@code manual}, {@code http} or
 * {@code simulator}.
 */
public interface OmniaBrainTransport {

    String name();

    /** Whether outbox events stay for manual loading instead of being sent. */
    default boolean manual() {
        return false;
    }

    /**
     * Sends one outbox event.
     *
     * @throws TransportException when it was not accepted; {@code permanent} means retrying will not help
     */
    Delivery deliver(OutboundMessage message);

    ChargeLink requestCharge(ChargeOrder order, OmniaBrainPort.Customer customer);

    boolean refund(RefundOrder order);

    /** An outbox event as it travels: the envelope is built from these fields and the data JSON. */
    record OutboundMessage(UUID eventId, String type, int version, String idempotencyKey, Instant occurredAt,
                           String dataJson) {
    }

    /** @param confirmed OmniaBrain registered it already (no later confirmation needed) */
    record Delivery(String externalRef, boolean confirmed) {
    }

    class TransportException extends RuntimeException {
        private final boolean permanent;

        public TransportException(String message, boolean permanent) {
            super(message);
            this.permanent = permanent;
        }

        public boolean permanent() {
            return permanent;
        }
    }
}
