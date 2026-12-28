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

/** Difference found by the daily reconciliation (design D7), shown in the backoffice until someone resolves it. */
@Entity
@Table(name = "omniabrain_alert", schema = "integration")
public class IntegrationAlert extends PanacheEntityBase {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20)
    private AlertKind kind;

    @Column(name = "outbox_id", nullable = false)
    private UUID outboxId;

    @Column(name = "event_type", nullable = false, length = 60)
    private String eventType;

    @Column(name = "reference", length = 120)
    private String reference;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolved_by", length = 255)
    private String resolvedBy;

    protected IntegrationAlert() {
    }

    public static IntegrationAlert of(AlertKind kind, OutboundEvent event, String detail, Instant now) {
        IntegrationAlert alert = new IntegrationAlert();
        alert.id = UUID.randomUUID();
        alert.kind = kind;
        alert.outboxId = event.getId();
        alert.eventType = event.getEventType();
        alert.reference = event.getReference();
        alert.detail = detail == null || detail.length() <= 500 ? detail : detail.substring(0, 500);
        alert.createdAt = now;
        return alert;
    }

    public boolean resolve(String by, Instant now) {
        if (resolvedAt != null) {
            return false;
        }
        resolvedAt = now;
        resolvedBy = by;
        return true;
    }

    public UUID getId() {
        return id;
    }

    public AlertKind getKind() {
        return kind;
    }

    public UUID getOutboxId() {
        return outboxId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getReference() {
        return reference;
    }

    public String getDetail() {
        return detail;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public String getResolvedBy() {
        return resolvedBy;
    }
}
