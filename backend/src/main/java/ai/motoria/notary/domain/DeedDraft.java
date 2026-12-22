package ai.motoria.notary.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.util.Objects;
import java.util.UUID;

/**
 * An immutable version of the draft of the deed (add-modulo-notarios D8). Its PDF (marked «BORRADOR – no es la
 * escritura») is stored in the private bucket; its SHA-256 is the fingerprint each party accepts.
 */
@Entity
@Immutable
@Table(name = "deed_draft", schema = "notary")
public class DeedDraft extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "transfer_id", nullable = false)
    private UUID transferId;

    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "body", nullable = false)
    private String body;

    @Column(name = "template_id")
    private UUID templateId;

    @Column(name = "change_note", length = 500)
    private String changeNote;

    @Column(name = "pdf_key", nullable = false, length = 200)
    private String pdfKey;

    @Column(name = "pdf_sha256", nullable = false, length = 64)
    private String pdfSha256;

    @Column(name = "pdf_size", nullable = false)
    private int pdfSize;

    protected DeedDraft() {
    }

    public static DeedDraft create(UUID transferId, int version, String body, UUID templateId, String changeNote,
                                   String pdfKey, String pdfSha256, int pdfSize) {
        DeedDraft draft = new DeedDraft();
        draft.id = UUID.randomUUID();
        draft.transferId = Objects.requireNonNull(transferId);
        draft.version = version;
        draft.body = Objects.requireNonNull(body);
        draft.templateId = templateId;
        draft.changeNote = changeNote == null || changeNote.isBlank() ? null
                : changeNote.trim().length() > 500 ? changeNote.trim().substring(0, 500) : changeNote.trim();
        draft.pdfKey = Objects.requireNonNull(pdfKey);
        draft.pdfSha256 = Objects.requireNonNull(pdfSha256);
        draft.pdfSize = pdfSize;
        return draft;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public int getVersion() {
        return version;
    }

    public String getBody() {
        return body;
    }

    public UUID getTemplateId() {
        return templateId;
    }

    public String getChangeNote() {
        return changeNote;
    }

    public String getPdfKey() {
        return pdfKey;
    }

    public String getPdfSha256() {
        return pdfSha256;
    }

    public int getPdfSize() {
        return pdfSize;
    }
}
