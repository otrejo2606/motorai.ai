package ai.motoria.notary.domain;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.persistence.AuditableEntity;
import ai.motoria.notary.exception.TransferErrorCodes;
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
 * A document of the file, uploaded by a party or the notary (private media, class NOTARY_DOCUMENT) and reviewed by the
 * notary. Replacing it keeps the former one with {@code supersededAt}.
 */
@Entity
@Table(name = "transfer_document", schema = "notary")
public class TransferDocument extends AuditableEntity {

    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "transfer_id", nullable = false, updatable = false)
    private UUID transferId;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, updatable = false, length = 40)
    private CaseDocumentType documentType;

    @Column(name = "party", nullable = false, updatable = false, length = 10)
    private String party;

    @Column(name = "media_id", nullable = false, updatable = false)
    private UUID mediaId;

    @Column(name = "uploaded_by", nullable = false, updatable = false)
    private UUID uploadedBy;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    @Column(name = "review_status", nullable = false, length = 10)
    private String reviewStatus;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "reviewed_by", length = 255)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "superseded_at")
    private Instant supersededAt;

    protected TransferDocument() {
    }

    /** A document the notary uploads is approved by the same act. */
    public static TransferDocument upload(UUID transferId, CaseDocumentType type, String party, UUID mediaId,
                                          UUID uploader, boolean byNotary, Instant now) {
        TransferDocument document = new TransferDocument();
        document.id = UUID.randomUUID();
        document.transferId = Objects.requireNonNull(transferId);
        document.documentType = Objects.requireNonNull(type);
        document.party = Objects.requireNonNull(party);
        document.mediaId = Objects.requireNonNull(mediaId);
        document.uploadedBy = Objects.requireNonNull(uploader);
        document.uploadedAt = now;
        document.reviewStatus = byNotary ? APPROVED : PENDING;
        if (byNotary) {
            document.reviewedBy = uploader.toString();
            document.reviewedAt = now;
        }
        return document;
    }

    public void review(boolean approved, String reason, String actor, Instant now) {
        String cleaned = reason == null || reason.isBlank() ? null : reason.trim();
        if (!approved && cleaned == null) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_REASON_REQUIRED,
                    "Rejecting a document needs a reason");
        }
        this.reviewStatus = approved ? APPROVED : REJECTED;
        this.rejectionReason = approved ? null : (cleaned.length() > 500 ? cleaned.substring(0, 500) : cleaned);
        this.reviewedBy = actor;
        this.reviewedAt = now;
    }

    public void supersede(Instant now) {
        this.supersededAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public CaseDocumentType getDocumentType() {
        return documentType;
    }

    public String getParty() {
        return party;
    }

    public UUID getMediaId() {
        return mediaId;
    }

    public UUID getUploadedBy() {
        return uploadedBy;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    public String getReviewStatus() {
        return reviewStatus;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getSupersededAt() {
        return supersededAt;
    }
}
