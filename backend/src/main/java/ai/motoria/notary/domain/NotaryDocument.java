package ai.motoria.notary.domain;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.persistence.AuditableEntity;
import ai.motoria.notary.exception.NotaryErrorCodes;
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
 * Current document of one type in an application (media object of kind NOTARY_DOCUMENT) and its review by the ADMIN.
 * Replacing the file sends the review back to PENDING.
 */
@Entity
@Table(name = "notary_document", schema = "notary")
public class NotaryDocument extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 40)
    private NotaryDocumentType documentType;

    @Column(name = "media_id", nullable = false)
    private UUID mediaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 20)
    private DocumentReviewStatus reviewStatus;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "reviewed_by", length = 255)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt;

    protected NotaryDocument() {
    }

    public static NotaryDocument attach(UUID applicationId, NotaryDocumentType type, UUID mediaId, Instant now) {
        NotaryDocument document = new NotaryDocument();
        document.id = UUID.randomUUID();
        document.applicationId = Objects.requireNonNull(applicationId);
        document.documentType = Objects.requireNonNull(type);
        document.mediaId = Objects.requireNonNull(mediaId);
        document.reviewStatus = DocumentReviewStatus.PENDING;
        document.uploadedAt = Objects.requireNonNull(now);
        return document;
    }

    public void replace(UUID newMediaId, Instant now) {
        this.mediaId = Objects.requireNonNull(newMediaId);
        this.reviewStatus = DocumentReviewStatus.PENDING;
        this.rejectionReason = null;
        this.reviewedBy = null;
        this.reviewedAt = null;
        this.uploadedAt = Objects.requireNonNull(now);
    }

    /**
     * @param decision ACCEPTED or REJECTED; a rejection needs a reason the applicant will read
     */
    public void review(DocumentReviewStatus decision, String reason, String reviewer, Instant now) {
        if (decision == null || decision == DocumentReviewStatus.PENDING) {
            throw new BusinessRuleException(NotaryErrorCodes.NOTARY_DATA_INVALID, "The decision must be ACCEPTED or REJECTED");
        }
        String trimmed = reason == null ? null : reason.trim();
        if (decision == DocumentReviewStatus.REJECTED && (trimmed == null || trimmed.isEmpty())) {
            throw new BusinessRuleException(NotaryErrorCodes.NOTARY_DOCUMENT_REASON_REQUIRED,
                    "A rejected document needs a reason");
        }
        this.reviewStatus = decision;
        this.rejectionReason = decision == DocumentReviewStatus.REJECTED ? trimmed : null;
        this.reviewedBy = Objects.requireNonNull(reviewer);
        this.reviewedAt = Objects.requireNonNull(now);
    }

    public boolean isAccepted() {
        return reviewStatus == DocumentReviewStatus.ACCEPTED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public NotaryDocumentType getDocumentType() {
        return documentType;
    }

    public UUID getMediaId() {
        return mediaId;
    }

    public DocumentReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }
}
