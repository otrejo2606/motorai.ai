package ai.motoria.notary.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * An entry of the log of the file (bitácora): who saw, downloaded, edited, accepted or signed, and when. Append only (a
 * database trigger forbids updates). Never carries codes, identity numbers or document contents.
 */
@Entity
@Immutable
@Table(name = "case_event", schema = "notary")
public class CaseEvent extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "transfer_id", nullable = false)
    private UUID transferId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "actor_id", nullable = false, length = 255)
    private String actorId;

    @Column(name = "actor_role", nullable = false, length = 10)
    private String actorRole;

    @Column(name = "action", nullable = false, length = 40)
    private String action;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    protected CaseEvent() {
    }

    public static CaseEvent of(UUID transferId, String actorId, String actorRole, CaseAction action, String detail,
                               String ipAddress, Instant now) {
        CaseEvent event = new CaseEvent();
        event.id = UUID.randomUUID();
        event.transferId = Objects.requireNonNull(transferId);
        event.actorId = Objects.requireNonNull(actorId);
        event.actorRole = Objects.requireNonNull(actorRole);
        event.action = action.name();
        event.detail = detail == null ? null : detail.length() > 500 ? detail.substring(0, 500) : detail;
        event.ipAddress = ipAddress == null ? null : ipAddress.length() > 45 ? ipAddress.substring(0, 45) : ipAddress;
        event.occurredAt = Objects.requireNonNull(now);
        return event;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getActorId() {
        return actorId;
    }

    public String getActorRole() {
        return actorRole;
    }

    public String getAction() {
        return action;
    }

    public String getDetail() {
        return detail;
    }

    public String getIpAddress() {
        return ipAddress;
    }
}
