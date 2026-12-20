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
 * A message of a conversation. Inbound messages are stored once per Meta id (the webhook is idempotent); outbound
 * messages follow the status updates of Meta, which only move forward ({@link MessageStatus#canMoveTo}).
 */
@Entity(name = "MessagingMessage")
@Table(name = "message", schema = "messaging")
public class Message extends AuditableEntity {

    public static final int MAX_BODY = 4096;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "conversation_id", nullable = false, updatable = false)
    private UUID conversationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 3, updatable = false)
    private MessageDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 12, updatable = false)
    private MessageType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "author", nullable = false, length = 10, updatable = false)
    private MessageAuthor author;

    @Column(name = "body", length = MAX_BODY)
    private String body;

    @Column(name = "template_name", length = 100)
    private String templateName;

    @Column(name = "wa_message_id", length = 128)
    private String waMessageId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private MessageStatus status;

    @Column(name = "error_code", length = 40)
    private String errorCode;

    @Column(name = "operator", length = 255)
    private String operator;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Column(name = "status_at", nullable = false)
    private Instant statusAt;

    protected Message() {
    }

    public static Message inbound(UUID conversationId, MessageType type, String body, String waMessageId, Instant at) {
        Message message = base(conversationId, MessageDirection.IN, type, MessageAuthor.CUSTOMER, body, at);
        message.waMessageId = waMessageId;
        message.status = MessageStatus.RECEIVED;
        return message;
    }

    public static Message outbound(UUID conversationId, MessageType type, MessageAuthor author, String body,
                                   String templateName, String operator, Instant at) {
        if (author == MessageAuthor.CUSTOMER) {
            throw new IllegalArgumentException("The customer does not send outbound messages");
        }
        if (type == MessageType.TEMPLATE && (templateName == null || templateName.isBlank())) {
            throw new IllegalArgumentException("A template message needs its name");
        }
        Message message = base(conversationId, MessageDirection.OUT, type, author, body, at);
        message.templateName = templateName;
        message.operator = operator;
        message.status = MessageStatus.QUEUED;
        return message;
    }

    private static Message base(UUID conversationId, MessageDirection direction, MessageType type, MessageAuthor author,
                                String body, Instant at) {
        Message message = new Message();
        message.id = UUID.randomUUID();
        message.conversationId = Objects.requireNonNull(conversationId);
        message.direction = direction;
        message.type = type;
        message.author = author;
        message.body = body == null ? null : (body.length() > MAX_BODY ? body.substring(0, MAX_BODY) : body);
        message.sentAt = at;
        message.statusAt = at;
        return message;
    }

    /** The gateway accepted the message. */
    public void accepted(String providerMessageId, Instant at) {
        waMessageId = providerMessageId;
        moveTo(MessageStatus.SENT, null, at);
    }

    public void failed(String code, Instant at) {
        moveTo(MessageStatus.FAILED, code, at);
    }

    /**
     * A status update of Meta. @return false when ignored (out of order, repeated or not applicable)
     */
    public boolean moveTo(MessageStatus next, String code, Instant at) {
        if (direction != MessageDirection.OUT || !status.canMoveTo(next)) {
            return false;
        }
        status = next;
        statusAt = at;
        if (next == MessageStatus.FAILED) {
            errorCode = code == null ? null : (code.length() > 40 ? code.substring(0, 40) : code);
        }
        return true;
    }

    public UUID getId() {
        return id;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public MessageDirection getDirection() {
        return direction;
    }

    public MessageType getType() {
        return type;
    }

    public MessageAuthor getAuthor() {
        return author;
    }

    public String getBody() {
        return body;
    }

    public String getTemplateName() {
        return templateName;
    }

    public String getWaMessageId() {
        return waMessageId;
    }

    public MessageStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getOperator() {
        return operator;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getStatusAt() {
        return statusAt;
    }
}
