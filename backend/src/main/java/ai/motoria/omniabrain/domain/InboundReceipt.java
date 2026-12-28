package ai.motoria.omniabrain.domain;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Idempotency of inbound webhooks: one row per OmniaBrain event processed (design D7). */
@Entity
@Table(name = "omniabrain_inbound_receipt", schema = "integration")
public class InboundReceipt extends PanacheEntityBase {

    @Id
    @Column(name = "event_id", nullable = false, length = 120)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 60)
    private String eventType;

    @Column(name = "outcome", nullable = false, length = 20)
    private String outcome;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    protected InboundReceipt() {
    }

    public static InboundReceipt of(String eventId, String eventType, String outcome, Instant at) {
        InboundReceipt receipt = new InboundReceipt();
        receipt.eventId = eventId;
        receipt.eventType = eventType;
        receipt.outcome = outcome.length() > 20 ? outcome.substring(0, 20) : outcome;
        receipt.receivedAt = at;
        return receipt;
    }

    public String getEventId() {
        return eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getOutcome() {
        return outcome;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }
}
