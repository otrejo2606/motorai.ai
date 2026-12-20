package ai.motoria.messaging.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/** A conversation points to an order, request or claim of another module (ids and codes only). */
@Entity(name = "MessagingConversationLink")
@Table(name = "conversation_link", schema = "messaging")
public class ConversationLink extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "conversation_id", nullable = false, updatable = false)
    private UUID conversationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20, updatable = false)
    private LinkKind kind;

    @Column(name = "ref_id", nullable = false, updatable = false)
    private UUID refId;

    @Column(name = "code", nullable = false, length = 20, updatable = false)
    private String code;

    protected ConversationLink() {
    }

    public static ConversationLink of(UUID conversationId, LinkKind kind, UUID refId, String code) {
        ConversationLink link = new ConversationLink();
        link.id = UUID.randomUUID();
        link.conversationId = Objects.requireNonNull(conversationId);
        link.kind = Objects.requireNonNull(kind);
        link.refId = Objects.requireNonNull(refId);
        link.code = Objects.requireNonNull(code);
        return link;
    }

    public UUID getId() {
        return id;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public LinkKind getKind() {
        return kind;
    }

    public UUID getRefId() {
        return refId;
    }

    public String getCode() {
        return code;
    }
}
