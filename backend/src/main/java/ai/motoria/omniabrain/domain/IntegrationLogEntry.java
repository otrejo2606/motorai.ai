package ai.motoria.omniabrain.domain;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Log (bitácora) of the integration (design D7 and D8, Ley 8968): what was sent or received, with which result and by
 * whom. Never personal data: types, references, outcome and a short technical detail.
 */
@Entity
@Table(name = "omniabrain_log", schema = "integration")
public class IntegrationLogEntry extends PanacheEntityBase {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "at", nullable = false)
    private Instant at;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 10)
    private LogDirection direction;

    @Column(name = "event_type", length = 60)
    private String eventType;

    @Column(name = "event_id", length = 120)
    private String eventId;

    @Column(name = "reference", length = 120)
    private String reference;

    @Column(name = "outcome", nullable = false, length = 24)
    private String outcome;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "actor", nullable = false, length = 255)
    private String actor;

    protected IntegrationLogEntry() {
    }

    public static IntegrationLogEntry of(LogDirection direction, String eventType, String eventId, String reference,
                                         String outcome, String detail, String actor, Instant at) {
        IntegrationLogEntry entry = new IntegrationLogEntry();
        entry.id = UUID.randomUUID();
        entry.at = at;
        entry.direction = direction;
        entry.eventType = limit(eventType, 60);
        entry.eventId = limit(eventId, 120);
        entry.reference = limit(reference, 120);
        entry.outcome = limit(outcome == null ? "-" : outcome, 24);
        entry.detail = limit(detail, 500);
        entry.actor = limit(actor == null ? "system" : actor, 255);
        return entry;
    }

    private static String limit(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    public UUID getId() {
        return id;
    }

    public Instant getAt() {
        return at;
    }

    public LogDirection getDirection() {
        return direction;
    }

    public String getEventType() {
        return eventType;
    }

    public String getEventId() {
        return eventId;
    }

    public String getReference() {
        return reference;
    }

    public String getOutcome() {
        return outcome;
    }

    public String getDetail() {
        return detail;
    }

    public String getActor() {
        return actor;
    }
}
