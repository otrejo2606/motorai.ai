package ai.motoria.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A provider event processed once: (provider, event_id) is unique, so a repeated webhook is ignored. Only the fields
 * Motoria needs are kept, never the raw payload (data minimization, Ley 8968; ISO 27001 A.5.34).
 */
@Entity
@Table(name = "provider_event", schema = "payment")
public class ProviderEvent {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "provider", nullable = false, length = 30)
    private String provider;

    @Column(name = "event_id", nullable = false, length = 120)
    private String eventId;

    @Column(name = "charge_id")
    private UUID chargeId;

    @Column(name = "type", nullable = false, length = 20)
    private String type;

    @Column(name = "amount", precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 30)
    private ProviderEventOutcome outcome;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    protected ProviderEvent() {
    }

    public static ProviderEvent record(String provider, String eventId, UUID chargeId, String type, BigDecimal amount,
                                       String currency, ProviderEventOutcome outcome, Instant now) {
        ProviderEvent event = new ProviderEvent();
        event.id = UUID.randomUUID();
        event.provider = provider;
        event.eventId = eventId;
        event.chargeId = chargeId;
        event.type = type;
        event.amount = amount;
        event.currency = currency;
        event.outcome = outcome;
        event.receivedAt = now;
        return event;
    }

    public void setOutcome(ProviderEventOutcome outcome) {
        this.outcome = outcome;
    }

    public UUID getId() {
        return id;
    }

    public String getProvider() {
        return provider;
    }

    public String getEventId() {
        return eventId;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public String getType() {
        return type;
    }

    public ProviderEventOutcome getOutcome() {
        return outcome;
    }
}
