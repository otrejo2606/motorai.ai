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
 * One check of the file: AUTO when Motoria has the data (identity level, Registro), MANUAL when the notary checked it
 * with evidence (a note and, optionally, a document of the file).
 */
@Entity
@Table(name = "transfer_check", schema = "notary")
public class TransferCheck extends AuditableEntity {

    public static final String AUTO = "AUTO";
    public static final String MANUAL = "MANUAL";

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "transfer_id", nullable = false, updatable = false)
    private UUID transferId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 30)
    private CheckKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private CheckStatus status;

    @Column(name = "source", nullable = false, length = 10)
    private String source;

    @Column(name = "detail", length = 300)
    private String detail;

    @Column(name = "evidence_document_id")
    private UUID evidenceDocumentId;

    @Column(name = "checked_by", length = 255)
    private String checkedBy;

    @Column(name = "checked_at")
    private Instant checkedAt;

    protected TransferCheck() {
    }

    public static TransferCheck pending(UUID transferId, CheckKind kind) {
        TransferCheck check = new TransferCheck();
        check.id = UUID.randomUUID();
        check.transferId = Objects.requireNonNull(transferId);
        check.kind = Objects.requireNonNull(kind);
        check.status = CheckStatus.PENDING;
        check.source = AUTO;
        return check;
    }

    /** An automatic result never overwrites what the notary checked by hand. */
    public boolean recordAuto(CheckStatus result, String text, Instant now) {
        if (MANUAL.equals(source)) {
            return false;
        }
        this.status = result;
        this.detail = trim(text);
        this.checkedBy = "motoria";
        this.checkedAt = now;
        return true;
    }

    public void recordManual(CheckStatus result, String text, UUID evidence, String actor, Instant now) {
        this.status = Objects.requireNonNull(result);
        this.source = MANUAL;
        this.detail = trim(text);
        this.evidenceDocumentId = evidence;
        this.checkedBy = actor;
        this.checkedAt = now;
    }

    private static String trim(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.trim();
        return value.length() > 300 ? value.substring(0, 300) : value;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public CheckKind getKind() {
        return kind;
    }

    public CheckStatus getStatus() {
        return status;
    }

    public String getSource() {
        return source;
    }

    public String getDetail() {
        return detail;
    }

    public UUID getEvidenceDocumentId() {
        return evidenceDocumentId;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }
}
