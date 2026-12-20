package ai.motoria.messaging.dto;

import ai.motoria.messaging.domain.ConversationState;
import ai.motoria.messaging.domain.LinkKind;
import ai.motoria.messaging.domain.MessageAuthor;
import ai.motoria.messaging.domain.MessageDirection;
import ai.motoria.messaging.domain.MessageStatus;
import ai.motoria.messaging.domain.MessageType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Responses of the WhatsApp backoffice (add-whatsapp-asistente). */
public final class WhatsAppViews {

    private WhatsAppViews() {
    }

    /** List row: the number is masked; the preview is the start of the last message. */
    public record ConversationSummary(UUID id, String phoneMasked, String profileName, boolean linkedUser,
                                      ConversationState state, String assignedTo, boolean assignedToMe,
                                      Instant lastInboundAt, boolean windowOpen, Instant windowClosesAt,
                                      String lastMessagePreview, MessageDirection lastMessageDirection) {
    }

    public record ConversationDetail(UUID id, String phone, String profileName, UUID userId, ConversationState state,
                                     String assignedTo, boolean assignedToMe, String handoffReason, Instant handoffAt,
                                     Instant lastInboundAt, boolean windowOpen, Instant windowClosesAt, boolean optIn,
                                     String botFlow, List<LinkView> links, List<MessageView> messages) {
    }

    public record MessageView(UUID id, MessageDirection direction, MessageType type, MessageAuthor author, String body,
                              String templateName, MessageStatus status, String errorCode, String operator,
                              Instant sentAt, Instant statusAt) {
    }

    public record LinkView(LinkKind kind, UUID refId, String code) {
    }

    public record TemplateView(String key, String name, String language, int parameters, String category) {
    }

    /** State of the channel for the page header and the simulator panel. */
    public record ChannelStatus(String gateway, boolean configured, boolean simulator, boolean webhookReady,
                                boolean notificationsEnabled, long waitingForPerson, long withOperator,
                                List<TemplateView> templates) {
    }
}
