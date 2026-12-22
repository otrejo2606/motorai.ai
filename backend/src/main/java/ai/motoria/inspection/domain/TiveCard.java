package ai.motoria.inspection.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * TIVE card of DEKRA uploaded by the seller of a listing (add-lectura-tive-dekra, design D4). The original file is kept
 * as private evidence (the key is built from ids, never from the file name); {@code extracted} is what Motoria read
 * and {@code confirmed} what the backoffice analyst confirmed, both as JSON of {@link TiveData}. Only a CONFIRMED card
 * counts; the columns of the confirmed data (outcome, dates) serve the queries.
 */
@Entity
@Table(name = "tive_card", schema = "inspection")
public class TiveCard extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "vehicle_id")
    private UUID vehicleId;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private TiveCardStatus status;

    @Column(name = "storage_key", nullable = false, length = 200)
    private String storageKey;

    @Column(name = "file_name", length = 200)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 60)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private int sizeBytes;

    @Column(name = "sha256", nullable = false, length = 64)
    private String sha256;

    /** RULES (text of the PDF) or AI (photo or scanned PDF). */
    @Column(name = "source", nullable = false, length = 8)
    private String source;

    @Column(name = "ai_inference_id")
    private UUID aiInferenceId;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "extracted", nullable = false)
    private String extracted;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "confirmed")
    private String confirmed;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", length = 16)
    private TiveOutcome outcome;

    @Enumerated(EnumType.STRING)
    @Column(name = "worst_rating", length = 10)
    private TiveRating worstRating;

    @Column(name = "inspection_date")
    private LocalDate inspectionDate;

    @Column(name = "valid_until")
    private LocalDate validUntil;

    @Column(name = "reinspection_deadline")
    private LocalDate reinspectionDeadline;

    @Column(name = "odometer_km")
    private Integer odometerKm;

    @Column(name = "reviewed_by", length = 120)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    protected TiveCard() {
    }

    public static TiveCard upload(UUID id, UUID listingId, UUID vehicleId, UUID sellerId, String storageKey,
                                  String fileName, String contentType, int sizeBytes, String sha256, String source,
                                  UUID aiInferenceId, String extractedJson) {
        TiveCard card = new TiveCard();
        card.id = id;
        card.listingId = listingId;
        card.vehicleId = vehicleId;
        card.sellerId = sellerId;
        card.status = TiveCardStatus.PENDING_REVIEW;
        card.storageKey = storageKey;
        card.fileName = fileName;
        card.contentType = contentType;
        card.sizeBytes = sizeBytes;
        card.sha256 = sha256;
        card.source = source;
        card.aiInferenceId = aiInferenceId;
        card.extracted = extractedJson;
        return card;
    }

    /** The analyst confirmed the data (corrected or not); only now the card counts. */
    public void confirm(String confirmedJson, TiveData data, TivePolicy.Assessment assessment, String reviewer,
                        String note, Instant now) {
        if (status != TiveCardStatus.PENDING_REVIEW && status != TiveCardStatus.CONFIRMED) {
            throw new IllegalStateException("The TIVE card cannot be confirmed in status " + status);
        }
        this.status = TiveCardStatus.CONFIRMED;
        this.confirmed = confirmedJson;
        this.outcome = assessment.outcome();
        this.worstRating = assessment.worstRating();
        this.inspectionDate = data.inspectionDate();
        this.validUntil = data.validUntil() == null ? null : data.validUntil().atEndOfMonth();
        this.reinspectionDeadline = data.reinspectionDeadline();
        this.odometerKm = data.odometerKm();
        review(reviewer, note, now);
    }

    public void reject(String reviewer, String note, Instant now) {
        if (status != TiveCardStatus.PENDING_REVIEW) {
            throw new IllegalStateException("Only a pending TIVE card can be rejected");
        }
        this.status = TiveCardStatus.REJECTED;
        review(reviewer, note, now);
    }

    /** A newer card of the same listing replaces this one. */
    public void supersede() {
        if (status == TiveCardStatus.PENDING_REVIEW || status == TiveCardStatus.CONFIRMED) {
            this.status = TiveCardStatus.SUPERSEDED;
        }
    }

    private void review(String reviewer, String note, Instant now) {
        this.reviewedBy = reviewer;
        this.reviewedAt = now;
        this.reviewNote = note == null || note.isBlank() ? null : note.strip();
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public TiveCardStatus getStatus() {
        return status;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public int getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public String getSource() {
        return source;
    }

    public UUID getAiInferenceId() {
        return aiInferenceId;
    }

    public String getExtracted() {
        return extracted;
    }

    public String getConfirmed() {
        return confirmed;
    }

    public TiveOutcome getOutcome() {
        return outcome;
    }

    public TiveRating getWorstRating() {
        return worstRating;
    }

    public LocalDate getInspectionDate() {
        return inspectionDate;
    }

    public LocalDate getValidUntil() {
        return validUntil;
    }

    public LocalDate getReinspectionDeadline() {
        return reinspectionDeadline;
    }

    public Integer getOdometerKm() {
        return odometerKm;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public String getReviewNote() {
        return reviewNote;
    }
}
