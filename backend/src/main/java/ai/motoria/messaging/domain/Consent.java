package ai.motoria.messaging.domain;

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
 * Consent to receive proactive WhatsApp notices (Ley 8968). Append-only: each change is a new row and the latest row of
 * the number decides. Never updated or deleted.
 */
@Entity(name = "MessagingConsent")
@Table(name = "consent", schema = "messaging")
public class Consent extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "wa_id", nullable = false, length = 20, updatable = false)
    private String waId;

    @Column(name = "user_id", updatable = false)
    private UUID userId;

    @Column(name = "granted", nullable = false, updatable = false)
    private boolean granted;

    @Column(name = "version", nullable = false, length = 20, updatable = false)
    private String version;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12, updatable = false)
    private ConsentSource source;

    @Column(name = "evidence", length = 300, updatable = false)
    private String evidence;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    protected Consent() {
    }

    public static Consent record(String waId, UUID userId, boolean granted, String version, ConsentSource source,
                                 String evidence, Instant at) {
        Consent consent = new Consent();
        consent.id = UUID.randomUUID();
        consent.waId = Objects.requireNonNull(waId);
        consent.userId = userId;
        consent.granted = granted;
        consent.version = Objects.requireNonNull(version);
        consent.source = Objects.requireNonNull(source);
        consent.evidence = evidence == null ? null : (evidence.length() > 300 ? evidence.substring(0, 300) : evidence);
        consent.recordedAt = at;
        return consent;
    }

    public UUID getId() {
        return id;
    }

    public String getWaId() {
        return waId;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isGranted() {
        return granted;
    }

    public String getVersion() {
        return version;
    }

    public ConsentSource getSource() {
        return source;
    }

    public String getEvidence() {
        return evidence;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
