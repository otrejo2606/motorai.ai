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
 * «Hablar con asesor» or «Solicitar precio» of a premium or collection listing (add-gama-alta-coleccion): a buyer asks
 * Motoria's advisor, who calls back and, when the seller uses the assisted sale, registers the buyer there.
 */
@Entity
@Table(name = "advisor_request", schema = "highend")
public class AdvisorRequest extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "buyer_id", nullable = false)
    private UUID buyerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10)
    private AdvisorRequestKind kind;

    @Column(name = "message", length = 500)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AdvisorRequestStatus status = AdvisorRequestStatus.OPEN;

    @Column(name = "handled_note", length = 500)
    private String handledNote;

    @Column(name = "handled_by", length = 255)
    private String handledBy;

    @Column(name = "handled_at")
    private Instant handledAt;

    protected AdvisorRequest() {
    }

    public static AdvisorRequest open(UUID listingId, UUID buyerId, AdvisorRequestKind kind, String message) {
        AdvisorRequest request = new AdvisorRequest();
        request.id = UUID.randomUUID();
        request.listingId = listingId;
        request.buyerId = buyerId;
        request.kind = kind;
        request.message = message == null || message.isBlank() ? null : message.strip();
        return request;
    }

    public void handle(AdvisorRequestStatus next, String note, String subject, Instant now) {
        if (next == null || next == AdvisorRequestStatus.OPEN) {
            throw new IllegalArgumentException("Choose CONTACTED or CLOSED");
        }
        status = next;
        handledNote = note == null || note.isBlank() ? null : note.strip();
        handledBy = subject;
        handledAt = now;
    }

    public boolean isOpen() {
        return status == AdvisorRequestStatus.OPEN;
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public AdvisorRequestKind getKind() {
        return kind;
    }

    public String getMessage() {
        return message;
    }

    public AdvisorRequestStatus getStatus() {
        return status;
    }

    public String getHandledNote() {
        return handledNote;
    }

    public String getHandledBy() {
        return handledBy;
    }

    public Instant getHandledAt() {
        return handledAt;
    }
}
