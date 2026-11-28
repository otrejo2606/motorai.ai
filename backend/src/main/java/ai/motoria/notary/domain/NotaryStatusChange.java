package ai.motoria.notary.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Append-only history of the status of an application: who (created_by), when and why.
 */
@Entity
@Table(name = "notary_status_change", schema = "notary")
public class NotaryStatusChange extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 20)
    private NotaryStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 20)
    private NotaryStatus toStatus;

    @Column(name = "reason", length = 1000)
    private String reason;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    protected NotaryStatusChange() {
    }

    public static NotaryStatusChange of(UUID applicationId, NotaryStatus fromStatus, NotaryStatus toStatus,
                                            String reason, Instant changedAt) {
        NotaryStatusChange change = new NotaryStatusChange();
        change.id = UUID.randomUUID();
        change.applicationId = Objects.requireNonNull(applicationId);
        change.fromStatus = fromStatus;
        change.toStatus = Objects.requireNonNull(toStatus);
        change.reason = reason;
        change.changedAt = Objects.requireNonNull(changedAt);
        return change;
    }

    public UUID getId() {
        return id;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public NotaryStatus getFromStatus() {
        return fromStatus;
    }

    public NotaryStatus getToStatus() {
        return toStatus;
    }

    public String getReason() {
        return reason;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
