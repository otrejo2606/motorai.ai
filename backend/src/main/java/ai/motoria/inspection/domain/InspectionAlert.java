package ai.motoria.inspection.domain;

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
 * Alert raised by the inspection rules (F2 design D6). {@code detail} identifies the subject (for example the photo
 * slot) and never holds personal data. The analyst confirms or dismisses it; the rules never undo that decision.
 */
@Entity
@Table(name = "inspection_alert", schema = "inspection")
public class InspectionAlert extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "inspection_id", nullable = false)
    private UUID inspectionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, length = 40)
    private AlertCode code;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 10)
    private AlertSeverity severity;

    @Column(name = "fraud_signal", nullable = false)
    private boolean fraudSignal;

    @Column(name = "detail", length = 500)
    private String detail;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AlertStatus status;

    @Column(name = "resolved_by", length = 255)
    private String resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolution_note", length = 500)
    private String resolutionNote;

    protected InspectionAlert() {
    }

    public static InspectionAlert raise(UUID inspectionId, AlertDraft draft) {
        InspectionAlert alert = new InspectionAlert();
        alert.id = UUID.randomUUID();
        alert.inspectionId = Objects.requireNonNull(inspectionId);
        alert.code = Objects.requireNonNull(draft.code());
        alert.severity = draft.code().severity();
        alert.fraudSignal = draft.code().fraudSignal();
        alert.detail = draft.detail();
        alert.status = AlertStatus.OPEN;
        return alert;
    }

    /**
     * @throws IllegalArgumentException when a fraud signal is dismissed without a note
     */
    public void resolve(AlertStatus decision, String note, String reviewer, Instant now) {
        if (decision == AlertStatus.OPEN) {
            throw new IllegalArgumentException("The analyst confirms or dismisses an alert");
        }
        if (decision == AlertStatus.DISMISSED && fraudSignal && (note == null || note.isBlank())) {
            throw new IllegalArgumentException("Dismissing a fraud signal needs a note");
        }
        this.status = decision;
        this.resolutionNote = note;
        this.resolvedBy = reviewer;
        this.resolvedAt = now;
    }

    public boolean counts() {
        return status != AlertStatus.DISMISSED;
    }

    public boolean isOpen() {
        return status == AlertStatus.OPEN;
    }

    public boolean sameAs(AlertDraft draft) {
        return code == draft.code() && Objects.equals(detail, draft.detail());
    }

    public UUID getId() {
        return id;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public AlertCode getCode() {
        return code;
    }

    public AlertSeverity getSeverity() {
        return severity;
    }

    public boolean isFraudSignal() {
        return fraudSignal;
    }

    public String getDetail() {
        return detail;
    }

    public AlertStatus getStatus() {
        return status;
    }

    public String getResolvedBy() {
        return resolvedBy;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public String getResolutionNote() {
        return resolutionNote;
    }
}
