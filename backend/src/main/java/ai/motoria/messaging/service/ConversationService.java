package ai.motoria.messaging.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.UserLookupPort;
import ai.motoria.messaging.domain.Conversation;
import ai.motoria.messaging.domain.ConversationState;
import ai.motoria.messaging.domain.CustomerServiceWindow;
import ai.motoria.messaging.domain.Message;
import ai.motoria.messaging.domain.MessageAuthor;
import ai.motoria.messaging.domain.MessageStatus;
import ai.motoria.messaging.domain.MessageType;
import ai.motoria.messaging.domain.WaIds;
import ai.motoria.messaging.dto.WhatsAppViews;
import ai.motoria.messaging.exception.WhatsAppErrorCodes;
import ai.motoria.messaging.integration.WebhookPayloads;
import ai.motoria.messaging.integration.WhatsAppGateway;
import ai.motoria.messaging.integration.WhatsAppSendException;
import ai.motoria.messaging.repository.ConversationLinkRepository;
import ai.motoria.messaging.repository.ConversationRepository;
import ai.motoria.messaging.repository.MessageRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Conversations of the WhatsApp channel (add-whatsapp-asistente, designs D2 to D5): stores each inbound message once
 * (by Meta's id), lets the assistant answer while the conversation is with it, sends through the gateway respecting the
 * 24-hour window (outside it only templates) and gives the backoffice its tray and actions.
 */
@ApplicationScoped
public class ConversationService {

    static final int TIMELINE = 200;
    static final int PREVIEW = 90;
    static final String ASSISTANT_FAILED = "Disculpe, tuvimos un problema. Una persona del equipo de Motoria le responderá"
            + " por este mismo chat.";

    @Inject
    ConversationRepository conversations;

    @Inject
    MessageRepository messages;

    @Inject
    ConversationLinkRepository links;

    @Inject
    WhatsAppGateway gateway;

    @Inject
    WhatsAppAssistant assistant;

    @Inject
    TemplateRegistry templates;

    @Inject
    ConsentService consents;

    @Inject
    UserLookupPort userLookup;

    @Inject
    WhatsAppSettings settings;

    @Inject
    Event<OutboundDispatcher.Queued> outbound;

    public enum Outcome {
        STORED,
        DUPLICATE,
        IGNORED
    }

    public record Received(Outcome outcome, UUID conversationId) {
    }

    // ---------- Inbound ----------

    /** Idempotent by Meta's message id: a repeated delivery changes nothing and sends nothing. */
    @Transactional
    public Received receive(InboundMessage inbound) {
        String waId = WaIds.normalize(inbound.from(), settings.defaultCountryCode());
        if (waId == null || inbound.waMessageId() == null || inbound.waMessageId().isBlank()) {
            return new Received(Outcome.IGNORED, null);
        }
        if (messages.existsByWaMessageId(inbound.waMessageId())) {
            return new Received(Outcome.DUPLICATE, null);
        }
        Instant at = inbound.at() == null ? Instant.now() : inbound.at();
        Conversation conversation = conversations.findByWaIdForUpdate(waId).orElseGet(() -> {
            Conversation created = Conversation.open(waId, inbound.profileName(),
                    userLookup.findUserIdByPhone(waId).orElse(null));
            conversations.persist(created);
            return created;
        });
        String text = inbound.text() == null || inbound.text().isBlank() ? null : inbound.text().strip();
        messages.persist(Message.inbound(conversation.getId(), type(inbound.type()), text, inbound.waMessageId(), at));
        conversation.inbound(at, inbound.profileName());
        if (conversation.getState() == ConversationState.BOT) {
            Instant now = Instant.now();
            List<String> replies;
            try {
                replies = assistant.reply(conversation, text, now);
            } catch (RuntimeException exception) {
                // The message is kept and a person takes over; the customer is never left without an answer.
                Log.warnv("whatsapp.assistant.failed conversation={0} error={1}", conversation.getId(),
                        exception.getClass().getSimpleName());
                conversation.handOff("Error del asistente", now);
                replies = List.of(ASSISTANT_FAILED);
            }
            for (String reply : replies) {
                sendText(conversation, reply, MessageAuthor.BOT, null, now);
            }
        }
        return new Received(Outcome.STORED, conversation.getId());
    }

    /** Status of an outbound message; out-of-order and unknown ids are ignored. */
    @Transactional
    public boolean applyStatus(WebhookPayloads.StatusUpdate update) {
        MessageStatus next = switch (update.status().toLowerCase(Locale.ROOT)) {
            case "sent" -> MessageStatus.SENT;
            case "delivered" -> MessageStatus.DELIVERED;
            case "read" -> MessageStatus.READ;
            case "failed" -> MessageStatus.FAILED;
            default -> null;
        };
        if (next == null) {
            return false;
        }
        Optional<Message> message = messages.findByWaMessageIdForUpdate(update.messageId());
        return message.map(item -> item.moveTo(next, update.errorCode(), update.at() == null ? Instant.now() : update.at()))
                .orElse(false);
    }

    // ---------- Outbound ----------
    // Audit finding 12: the message is stored QUEUED here and OutboundDispatcher calls the gateway once the
    // transaction commits; the result (SENT or FAILED) is recorded in a short transaction of its own.

    /**
     * Free-form text: only within the 24-hour window. The message is stored QUEUED and sent after the commit; it is
     * kept even when the gateway fails.
     */
    public Message sendText(Conversation conversation, String body, MessageAuthor author, String operator, Instant now) {
        if (!conversation.windowOpen(now)) {
            throw new BusinessRuleException(WhatsAppErrorCodes.WHATSAPP_WINDOW_CLOSED,
                    "More than 24 hours since the customer wrote: only templates can be sent");
        }
        Message message = Message.outbound(conversation.getId(), MessageType.TEXT, author, body, null, operator, now);
        messages.persist(message);
        conversation.outbound(now);
        queue(new OutboundDispatcher.Queued(message.getId(), conversation.getId(), conversation.getWaId(), body, null),
                message, now);
        return message;
    }

    /** Template: allowed at any time (the caller checks the consent for proactive notices). Sent after the commit. */
    public Message sendTemplate(Conversation conversation, TemplateKey key, List<String> parameters,
                                MessageAuthor author, String operator, Instant now) {
        WhatsAppGateway.TemplateMessage template = templates.build(key, parameters);
        Message message = Message.outbound(conversation.getId(), MessageType.TEMPLATE, author,
                String.join(" · ", template.bodyParameters()), template.name(), operator, now);
        messages.persist(message);
        conversation.outbound(now);
        queue(new OutboundDispatcher.Queued(message.getId(), conversation.getId(), conversation.getWaId(), null,
                template), message, now);
        return message;
    }

    private void queue(OutboundDispatcher.Queued queued, Message message, Instant now) {
        if (outbound != null) {
            // Delivered to OutboundDispatcher when this transaction commits; never when it rolls back.
            outbound.fire(queued);
            return;
        }
        // Without the container (unit tests of this class): the call is made here.
        try {
            message.accepted((queued.template() == null
                    ? gateway.sendText(queued.waId(), queued.body())
                    : gateway.sendTemplate(queued.waId(), queued.template())).providerMessageId(), now);
        } catch (WhatsAppSendException exception) {
            message.failed(exception.code(), now);
        }
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<WhatsAppViews.ConversationSummary> list(String filter, int page, int size, String operator) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        Instant now = Instant.now();
        ConversationState state = null;
        boolean unassigned = false;
        Instant since = null;
        switch (filter == null ? "" : filter.toUpperCase(Locale.ROOT)) {
            case "BOT" -> state = ConversationState.BOT;
            case "HUMAN" -> state = ConversationState.HUMAN;
            case "CLOSED" -> state = ConversationState.CLOSED;
            case "UNASSIGNED" -> unassigned = true;
            case "WINDOW_OPEN" -> since = now.minus(CustomerServiceWindow.LENGTH);
            default -> {
                // every conversation
            }
        }
        PanacheQuery<Conversation> query = conversations.search(state, unassigned, since, safePage, safeSize);
        List<WhatsAppViews.ConversationSummary> items = query.list().stream()
                .map(conversation -> summary(conversation, operator, now)).toList();
        return new PageResponse<>(items, safePage, safeSize, query.count());
    }

    @Transactional
    public WhatsAppViews.ConversationDetail get(UUID id, String operator) {
        return detail(find(id, false), operator, Instant.now());
    }

    @Transactional
    public WhatsAppViews.ConversationDetail takeOver(UUID id, String operator) {
        Conversation conversation = find(id, true);
        transition(() -> conversation.takeOver(operator, Instant.now()));
        Log.infov("whatsapp.conversation.taken conversation={0}", id);
        return detail(conversation, operator, Instant.now());
    }

    @Transactional
    public WhatsAppViews.ConversationDetail returnToBot(UUID id, String operator) {
        Conversation conversation = find(id, true);
        transition(conversation::returnToBot);
        return detail(conversation, operator, Instant.now());
    }

    @Transactional
    public WhatsAppViews.ConversationDetail close(UUID id, String operator) {
        Conversation conversation = find(id, true);
        transition(() -> conversation.close(Instant.now()));
        return detail(conversation, operator, Instant.now());
    }

    /**
     * Reply of an operator. A conversation with the assistant is taken over first; one assigned to another operator
     * must be taken over explicitly. Outside the window the reply is refused (only templates).
     */
    @Transactional
    public WhatsAppViews.ConversationDetail reply(UUID id, String text, String operator) {
        Conversation conversation = find(id, true);
        Instant now = Instant.now();
        if (conversation.getState() == ConversationState.CLOSED) {
            throw new InvalidStateException(WhatsAppErrorCodes.WHATSAPP_INVALID_STATE, "The conversation is closed");
        }
        if (conversation.getAssignedTo() != null && !conversation.getAssignedTo().equals(operator)) {
            throw new BusinessRuleException(WhatsAppErrorCodes.WHATSAPP_NOT_ASSIGNED,
                    "Another operator has this conversation; take it over first");
        }
        if (!conversation.windowOpen(now)) {
            throw new BusinessRuleException(WhatsAppErrorCodes.WHATSAPP_WINDOW_CLOSED,
                    "More than 24 hours since the customer wrote: only templates can be sent");
        }
        if (conversation.getAssignedTo() == null) {
            conversation.takeOver(operator, now);
        }
        sendText(conversation, text.strip(), MessageAuthor.OPERATOR, operator, now);
        return detail(conversation, operator, now);
    }

    /** Outside the window: the approved «retomar conversación» template invites the customer to write again. */
    @Transactional
    public WhatsAppViews.ConversationDetail sendReopenTemplate(UUID id, String operator) {
        Conversation conversation = find(id, true);
        Instant now = Instant.now();
        if (conversation.windowOpen(now)) {
            throw new BusinessRuleException(WhatsAppErrorCodes.WHATSAPP_INVALID_STATE,
                    "The window is open: write a normal reply");
        }
        String name = conversation.getProfileName() == null || conversation.getProfileName().isBlank() ? "cliente"
                : conversation.getProfileName().strip().split("\\s+")[0];
        sendTemplate(conversation, TemplateKey.REOPEN, List.of(name), MessageAuthor.OPERATOR, operator, now);
        return detail(conversation, operator, now);
    }

    @Transactional
    public WhatsAppViews.ChannelStatus status() {
        long waiting = conversations.count("state = ?1 and assignedTo is null", ConversationState.HUMAN);
        long withOperator = conversations.count("state = ?1 and assignedTo is not null", ConversationState.HUMAN);
        boolean webhookReady = !settings.simulator() && notBlank(settings.appSecret()) && notBlank(settings.verifyToken());
        return new WhatsAppViews.ChannelStatus(gateway.name(), gateway.configured(), settings.simulator(), webhookReady,
                settings.notificationsEnabled(), waiting, withOperator, templates.entries().stream()
                .map(entry -> new WhatsAppViews.TemplateView(entry.key().name(), entry.name(), entry.language(),
                        entry.parameters(), entry.category()))
                .toList());
    }

    /** Simulator: a message as if the customer had written from this phone (only with the stub gateway). */
    public WhatsAppViews.ConversationDetail simulate(String phone, String name, String text, String operator) {
        if (!settings.simulator()) {
            throw new NotFoundException(WhatsAppErrorCodes.WHATSAPP_SIMULATOR_OFF, "The simulator is off");
        }
        String waId = WaIds.normalize(phone, settings.defaultCountryCode());
        if (waId == null) {
            throw new InvalidRequestException(WhatsAppErrorCodes.WHATSAPP_INVALID_PHONE, "Invalid phone");
        }
        Received received = receive(new InboundMessage("wamid.sim-" + UUID.randomUUID(), waId,
                name == null || name.isBlank() ? null : name.strip(), "text", text, Instant.now()));
        return get(received.conversationId(), operator);
    }

    // ---------- Helpers ----------

    private Conversation find(UUID id, boolean lock) {
        Optional<Conversation> conversation = lock ? conversations.findForUpdate(id) : conversations.findByIdOptional(id);
        return conversation.orElseThrow(() -> new NotFoundException(WhatsAppErrorCodes.WHATSAPP_CONVERSATION_NOT_FOUND,
                "Conversation not found"));
    }

    private static void transition(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(WhatsAppErrorCodes.WHATSAPP_INVALID_STATE, exception.getMessage());
        }
    }

    static MessageType type(String metaType) {
        if (metaType == null) {
            return MessageType.OTHER;
        }
        return switch (metaType) {
            case "text" -> MessageType.TEXT;
            case "button", "interactive" -> MessageType.INTERACTIVE;
            default -> MessageType.OTHER;
        };
    }

    private WhatsAppViews.ConversationSummary summary(Conversation conversation, String operator, Instant now) {
        Optional<Message> last = messages.last(conversation.getId());
        String preview = last.map(Message::getBody).map(body -> body.length() > PREVIEW
                ? body.substring(0, PREVIEW - 1) + "…" : body).orElse(null);
        return new WhatsAppViews.ConversationSummary(conversation.getId(), WaIds.masked(conversation.getWaId()),
                conversation.getProfileName(), conversation.getUserId() != null, conversation.getState(),
                conversation.getAssignedTo(), operator != null && operator.equals(conversation.getAssignedTo()),
                conversation.getLastInboundAt(), conversation.windowOpen(now),
                CustomerServiceWindow.closesAt(conversation.getLastInboundAt(), now), preview,
                last.map(Message::getDirection).orElse(null));
    }

    WhatsAppViews.ConversationDetail detail(Conversation conversation, String operator, Instant now) {
        List<WhatsAppViews.LinkView> linkViews = links.forConversation(conversation.getId()).stream()
                .map(link -> new WhatsAppViews.LinkView(link.getKind(), link.getRefId(), link.getCode())).toList();
        List<WhatsAppViews.MessageView> timeline = messages.timeline(conversation.getId(), TIMELINE).stream()
                .map(message -> new WhatsAppViews.MessageView(message.getId(), message.getDirection(),
                        message.getType(), message.getAuthor(), message.getBody(), message.getTemplateName(),
                        message.getStatus(), message.getErrorCode(), message.getOperator(), message.getSentAt(),
                        message.getStatusAt()))
                .toList();
        return new WhatsAppViews.ConversationDetail(conversation.getId(), "+" + conversation.getWaId(),
                conversation.getProfileName(), conversation.getUserId(), conversation.getState(),
                conversation.getAssignedTo(), operator != null && operator.equals(conversation.getAssignedTo()),
                conversation.getHandoffReason(), conversation.getHandoffAt(), conversation.getLastInboundAt(),
                conversation.windowOpen(now), CustomerServiceWindow.closesAt(conversation.getLastInboundAt(), now),
                consents.optedIn(conversation.getWaId()), conversation.getBotFlow(), linkViews, timeline);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
