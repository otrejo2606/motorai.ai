package ai.motoria.omniabrain.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One event for OmniaBrain in the transactional outbox (design D7): id, type, version, idempotency key and date. The
 * id travels as the event id; the idempotency key lets OmniaBrain (and Motoria) register the fact once.
 */
@Entity
@Table(name = "omniabrain_outbox", schema = "integration")
public class OutboundEvent extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "event_type", nullable = false, length = 60)
    private String eventType;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;

    @Column(name = "idempotency_key", nullable = false, length = 200, updatable = false)
    private String idempotencyKey;

    @Column(name = "reference", length = 120)
    private String reference;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "payload_json", nullable = false)
    private String payloadJson;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private OutboundStatus status;

    @Column(name = "adapter", nullable = false, length = 20)
    private String adapter;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "external_ref", length = 120)
    private String externalRef;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected OutboundEvent() {
    }

    public static OutboundEvent create(String eventType, int schemaVersion, String idempotencyKey, String reference,
                                       String payloadJson, String adapter, boolean manual, Instant now) {
        OutboundEvent event = new OutboundEvent();
        event.id = UUID.randomUUID();
        event.eventType = Objects.requireNonNull(eventType);
        event.schemaVersion = schemaVersion;
        event.idempotencyKey = limit(Objects.requireNonNull(idempotencyKey), 200);
        event.reference = reference == null ? null : limit(reference, 120);
        event.payloadJson = Objects.requireNonNull(payloadJson);
        event.adapter = Objects.requireNonNull(adapter);
        event.status = manual ? OutboundStatus.MANUAL : OutboundStatus.PENDING;
        event.occurredAt = now;
        event.nextAttemptAt = now;
        return event;
    }

    /** The adapter accepted it. {@code confirmed}: OmniaBrain already registered it (no later confirmation needed). */
    public void delivered(String externalRef, boolean confirmed, Instant now) {
        ensure(status.awaitsDispatch(), "deliver");
        attempts++;
        lockedUntil = null;
        lastError = null;
        sentAt = now;
        if (externalRef != null && !externalRef.isBlank()) {
            this.externalRef = limit(externalRef, 120);
        }
        status = confirmed ? OutboundStatus.CONFIRMED : OutboundStatus.SENT;
        if (confirmed) {
            confirmedAt = now;
        }
    }

    /** The manual adapter keeps it for loading by hand. */
    public void keepManual(Instant now) {
        ensure(status.awaitsDispatch(), "keep manual");
        status = OutboundStatus.MANUAL;
        lockedUntil = null;
        nextAttemptAt = now;
    }

    /**
     * A failed attempt. Retried with growing wait until {@code maxAttempts}; {@code permanent} (OmniaBrain refused the
     * content) goes straight to DEAD.
     */
    public void failed(String error, boolean permanent, int maxAttempts, Duration base, Duration max, Instant now) {
        ensure(status.awaitsDispatch(), "fail");
        attempts++;
        lockedUntil = null;
        lastError = error == null ? "error" : limit(error, 500);
        if (permanent || attempts >= maxAttempts) {
            status = OutboundStatus.DEAD;
            nextAttemptAt = now;
            return;
        }
        status = OutboundStatus.FAILED;
        nextAttemptAt = now.plus(backoff(attempts, base, max));
    }

    /** Wait after {@code attempts} failed attempts: base, 2·base, 4·base... up to max. */
    public static Duration backoff(int attempts, Duration base, Duration max) {
        int exponent = Math.max(0, Math.min(attempts - 1, 30));
        Duration wait;
        try {
            wait = base.multipliedBy(1L << exponent);
        } catch (ArithmeticException overflow) {
            return max;
        }
        return wait.compareTo(max) > 0 ? max : wait;
    }

    /**
     * OmniaBrain confirmed it (webhook, reconciliation): its word is final, also for an event Motoria still saw as
     * failed (for example the answer was lost after OmniaBrain registered it).
     */
    public boolean confirm(Instant now) {
        if (status == OutboundStatus.CONFIRMED) {
            return false;
        }
        status = OutboundStatus.CONFIRMED;
        lockedUntil = null;
        confirmedAt = now;
        if (sentAt == null) {
            sentAt = now;
        }
        return true;
    }

    /** An operator loaded a MANUAL event in OmniaBrain by hand. */
    public void markHandled(Instant now) {
        ensure(status == OutboundStatus.MANUAL, "mark handled");
        confirm(now);
    }

    /** An operator sends a failed or dead event again (attempts are reset). */
    public void retry(Instant now) {
        ensure(status == OutboundStatus.FAILED || status == OutboundStatus.DEAD, "retry");
        status = OutboundStatus.PENDING;
        attempts = 0;
        nextAttemptAt = now;
        lockedUntil = null;
    }

    public void lock(Instant until) {
        this.lockedUntil = until;
    }

    private void ensure(boolean condition, String action) {
        if (!condition) {
            throw new IllegalStateException("Cannot " + action + " an outbound event in status " + status);
        }
    }

    private static String limit(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    public UUID getId() {
        return id;
    }

    public String getEventType() {
        return eventType;
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getReference() {
        return reference;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public OutboundStatus getStatus() {
        return status;
    }

    public String getAdapter() {
        return adapter;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public String getLastError() {
        return lastError;
    }

    public String getExternalRef() {
        return externalRef;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }
}
