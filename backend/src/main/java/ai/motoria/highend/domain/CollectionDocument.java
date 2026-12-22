package ai.motoria.highend.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A document of a collection vehicle (invoices of the restoration, photos of the process, manual and period tools,
 * registry): declared by the seller, shown as «Verificado» or «Incluido» only after the backoffice checks it.
 */
@Entity
@Table(name = "collection_document", schema = "highend")
public class CollectionDocument extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 30)
    private DocumentKind kind;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "detail", length = 300)
    private String detail;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DocumentStatus status = DocumentStatus.PENDING;

    @Column(name = "review_note", length = 300)
    private String reviewNote;

    @Column(name = "reviewed_by", length = 255)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    protected CollectionDocument() {
    }

    public static CollectionDocument declare(UUID listingId, DocumentKind kind, String title, String detail) {
        CollectionDocument document = new CollectionDocument();
        document.id = UUID.randomUUID();
        document.listingId = listingId;
        document.kind = kind;
        document.title = title.strip();
        document.detail = detail == null || detail.isBlank() ? null : detail.strip();
        return document;
    }

    public void review(DocumentStatus result, String note, String subject, Instant now) {
        if (result == null || result == DocumentStatus.PENDING) {
            throw new IllegalArgumentException("Choose VERIFIED, INCLUDED or REJECTED");
        }
        if (result == DocumentStatus.REJECTED && (note == null || note.isBlank())) {
            throw new IllegalArgumentException("A rejection needs a reason");
        }
        status = result;
        reviewNote = note == null || note.isBlank() ? null : note.strip();
        reviewedBy = subject;
        reviewedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public DocumentKind getKind() {
        return kind;
    }

    public String getTitle() {
        return title;
    }

    public String getDetail() {
        return detail;
    }

    public DocumentStatus getStatus() {
        return status;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }
}
