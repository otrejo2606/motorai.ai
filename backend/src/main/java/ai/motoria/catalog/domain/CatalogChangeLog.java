package ai.motoria.catalog.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One write of an ADMIN on the catalog (V43 catalog.change_log): append only, never updated nor removed.
 */
@Entity
@Table(name = "change_log", schema = "catalog")
public class CatalogChangeLog extends AuditableEntity {

    public static final int MAX_TARGET = 160;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "action", nullable = false, length = 40, updatable = false)
    private String action;

    @Column(name = "target", nullable = false, length = MAX_TARGET, updatable = false)
    private String target;

    @Column(name = "actor", nullable = false, length = 255, updatable = false)
    private String actor;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected CatalogChangeLog() {
    }

    public static CatalogChangeLog of(String action, String target, String actor, Instant occurredAt) {
        CatalogChangeLog entry = new CatalogChangeLog();
        entry.id = UUID.randomUUID();
        entry.action = Objects.requireNonNull(action);
        String value = target == null || target.isBlank() ? "-" : target;
        entry.target = value.length() > MAX_TARGET ? value.substring(0, MAX_TARGET) : value;
        entry.actor = Objects.requireNonNull(actor);
        entry.occurredAt = Objects.requireNonNull(occurredAt);
        return entry;
    }

    public UUID getId() {
        return id;
    }

    public String getAction() {
        return action;
    }

    public String getTarget() {
        return target;
    }

    public String getActor() {
        return actor;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
