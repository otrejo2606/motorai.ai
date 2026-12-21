package ai.motoria.coverage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Timeline of a request, a claim or an included warranty, and the log of data sent to a partner (Ley 8968, design D8):
 * every DATA_SENT entry records when and to whom.
 */
@Entity
@Table(name = "event_log", schema = "coverage")
public class CoverageEvent {

    public enum Subject {
        REQUEST,
        CLAIM,
        INCLUDED_WARRANTY,
        /** Online insurance quote (design D14). */
        QUOTE
    }

    public enum Kind {
        STATUS,
        DATA_SENT,
        NOTE,
        OVERDUE
    }

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "subject_type", nullable = false, length = 20)
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    private Subject subjectType;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "kind", nullable = false, length = 20)
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    private Kind kind;

    @Column(name = "from_status", length = 25)
    private String fromStatus;

    @Column(name = "to_status", length = 25)
    private String toStatus;

    @Column(name = "note", length = 1000)
    private String note;

    @Column(name = "recipient", length = 160)
    private String recipient;

    @Column(name = "actor", nullable = false, length = 255)
    private String actor;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected CoverageEvent() {
    }

    public static CoverageEvent status(Subject subject, UUID subjectId, String from, String to, String note,
                                       String actor, Instant at) {
        CoverageEvent event = base(subject, subjectId, Kind.STATUS, actor, at);
        event.fromStatus = from;
        event.toStatus = to;
        event.note = cut(note);
        return event;
    }

    public static CoverageEvent dataSent(Subject subject, UUID subjectId, String recipient, String what, String actor,
                                         Instant at) {
        CoverageEvent event = base(subject, subjectId, Kind.DATA_SENT, actor, at);
        event.recipient = recipient == null ? null : recipient.length() > 160 ? recipient.substring(0, 160) : recipient;
        event.note = cut(what);
        return event;
    }

    public static CoverageEvent of(Subject subject, UUID subjectId, Kind kind, String note, String actor, Instant at) {
        CoverageEvent event = base(subject, subjectId, kind, actor, at);
        event.note = cut(note);
        return event;
    }

    private static CoverageEvent base(Subject subject, UUID subjectId, Kind kind, String actor, Instant at) {
        CoverageEvent event = new CoverageEvent();
        event.id = UUID.randomUUID();
        event.subjectType = Objects.requireNonNull(subject);
        event.subjectId = Objects.requireNonNull(subjectId);
        event.kind = kind;
        event.actor = actor == null ? "system" : actor;
        event.occurredAt = Objects.requireNonNull(at);
        return event;
    }

    private static String cut(String note) {
        return note == null || note.isBlank() ? null : note.length() > 1000 ? note.substring(0, 1000) : note;
    }

    public UUID getId() {
        return id;
    }

    public Subject getSubjectType() {
        return subjectType;
    }

    public UUID getSubjectId() {
        return subjectId;
    }

    public Kind getKind() {
        return kind;
    }

    public String getFromStatus() {
        return fromStatus;
    }

    public String getToStatus() {
        return toStatus;
    }

    public String getNote() {
        return note;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getActor() {
        return actor;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
