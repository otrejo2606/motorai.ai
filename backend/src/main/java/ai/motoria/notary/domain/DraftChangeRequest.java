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

/** «Pedir un cambio»: a party's comment to the notary on one version of the draft. */
@Entity
@Table(name = "draft_change_request", schema = "notary")
public class DraftChangeRequest extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "transfer_id", nullable = false, updatable = false)
    private UUID transferId;

    @Column(name = "draft_version", nullable = false, updatable = false)
    private int draftVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "party", nullable = false, updatable = false, length = 10)
    private TransferParty party;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "comment", nullable = false, updatable = false, length = 1000)
    private String comment;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolved_by", length = 255)
    private String resolvedBy;

    @Column(name = "resolution", length = 500)
    private String resolution;

    protected DraftChangeRequest() {
    }

    public static DraftChangeRequest create(UUID transferId, int version, TransferParty party, UUID userId,
                                            String comment) {
        DraftChangeRequest request = new DraftChangeRequest();
        request.id = UUID.randomUUID();
        request.transferId = Objects.requireNonNull(transferId);
        request.draftVersion = version;
        request.party = Objects.requireNonNull(party);
        request.userId = Objects.requireNonNull(userId);
        String text = comment.trim();
        request.comment = text.length() > 1000 ? text.substring(0, 1000) : text;
        return request;
    }

    public void resolve(String text, String actor, Instant now) {
        if (resolvedAt == null) {
            this.resolvedAt = now;
            this.resolvedBy = actor;
            String cleaned = text == null || text.isBlank() ? null : text.trim();
            this.resolution = cleaned == null ? null : cleaned.length() > 500 ? cleaned.substring(0, 500) : cleaned;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public int getDraftVersion() {
        return draftVersion;
    }

    public TransferParty getParty() {
        return party;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getComment() {
        return comment;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public String getResolution() {
        return resolution;
    }
}
