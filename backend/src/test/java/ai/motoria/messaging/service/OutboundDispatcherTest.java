package ai.motoria.messaging.service;

import ai.motoria.messaging.domain.Conversation;
import ai.motoria.messaging.domain.Message;
import ai.motoria.messaging.domain.MessageAuthor;
import ai.motoria.messaging.domain.MessageStatus;
import ai.motoria.messaging.domain.MessageType;
import ai.motoria.messaging.integration.StubWhatsAppGateway;
import ai.motoria.messaging.integration.WhatsAppGateway;
import ai.motoria.messaging.integration.WhatsAppSendException;
import ai.motoria.messaging.repository.ConversationRepository;
import ai.motoria.messaging.repository.MessageRepository;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Audit finding 12: the WhatsApp messages are sent after the commit and their result is recorded afterwards. */
class OutboundDispatcherTest {

    private final MessageRepository messages = mock(MessageRepository.class);
    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final StubWhatsAppGateway stub = new StubWhatsAppGateway();
    private final List<String> order = new ArrayList<>();
    private OutboundDispatcher dispatcher;
    private Conversation conversation;

    @BeforeEach
    void setUp() {
        dispatcher = new OutboundDispatcher();
        dispatcher.gateway = stub;
        dispatcher.messages = messages;
        dispatcher.conversations = conversations;
        dispatcher.inNewTransaction = work -> {
            order.add("transaction");
            work.run();
        };
        conversation = Conversation.open("50688887777", "Ana", null);
        conversation.inbound(Instant.now(), "Ana");
        when(conversations.findById(conversation.getId())).thenReturn(conversation);
    }

    private Message queued(MessageType type, Instant at) {
        Message message = Message.outbound(conversation.getId(), type, MessageAuthor.BOT, "Hola",
                type == MessageType.TEMPLATE ? "motoria_plantilla" : null, null, at);
        when(messages.findById(message.getId(), LockModeType.PESSIMISTIC_WRITE)).thenReturn(message);
        return message;
    }

    private OutboundDispatcher.Queued text(Message message) {
        return new OutboundDispatcher.Queued(message.getId(), conversation.getId(), conversation.getWaId(), "Hola",
                null);
    }

    @Test
    void theMessageIsSentAndThenRecordedAsSent() {
        Message message = queued(MessageType.TEXT, Instant.now());

        dispatcher.onQueued(text(message));

        assertEquals(1, stub.sent().size());
        assertEquals(MessageStatus.SENT, message.getStatus());
        assertNotNull(message.getWaMessageId());
        assertEquals(List.of("transaction"), order, "one short transaction, after the call to the gateway");
    }

    @Test
    void aRejectedMessageIsRecordedAsFailedWithItsCode() {
        WhatsAppGateway failing = mock(WhatsAppGateway.class);
        when(failing.sendText(anyString(), anyString())).thenThrow(new WhatsAppSendException("131047", "window"));
        dispatcher.gateway = failing;
        Message message = queued(MessageType.TEXT, Instant.now());

        dispatcher.onQueued(text(message));

        assertEquals(MessageStatus.FAILED, message.getStatus());
        assertEquals("131047", message.getErrorCode());
    }

    @Test
    void aMessageAlreadyResolvedIsNotTouchedAgain() {
        Message message = queued(MessageType.TEXT, Instant.now());
        message.accepted("wamid.first", Instant.now());

        dispatcher.onQueued(text(message));

        assertEquals("wamid.first", message.getWaMessageId());
        assertEquals(MessageStatus.SENT, message.getStatus());
    }

    @Test
    void anErrorWhileRecordingNeverReachesTheRequestThatQueuedTheMessage() {
        Message message = queued(MessageType.TEXT, Instant.now());
        dispatcher.inNewTransaction = work -> {
            throw new IllegalStateException("database down");
        };

        dispatcher.onQueued(text(message));

        assertEquals(MessageStatus.QUEUED, message.getStatus(), "the sweep takes it later");
    }

    @Test
    void theSweepSendsTheTextsLeftInTheQueueAndClosesWhatCannotBeSent() {
        Instant old = Instant.now().minus(Duration.ofMinutes(10));
        Message text = queued(MessageType.TEXT, old);
        Message template = queued(MessageType.TEMPLATE, old);
        when(messages.staleQueued(any(), anyInt())).thenReturn(List.of(text, template));

        assertEquals(2, dispatcher.sweep());

        assertEquals(MessageStatus.SENT, text.getStatus());
        assertEquals(1, stub.sent().size());
        assertEquals(MessageStatus.FAILED, template.getStatus(), "a template cannot be rebuilt from its row");
        assertEquals(OutboundDispatcher.NOT_SENT, template.getErrorCode());
    }

    @Test
    void theSweepDoesNotSendAFreeTextOutsideTheWindow() {
        Conversation closed = Conversation.open("50688880000", "Luis", null);
        closed.inbound(Instant.now().minus(Duration.ofHours(30)), "Luis");
        Message message = Message.outbound(closed.getId(), MessageType.TEXT, MessageAuthor.BOT, "Hola", null, null,
                Instant.now().minus(Duration.ofHours(29)));
        when(conversations.findById(closed.getId())).thenReturn(closed);
        when(messages.staleQueued(any(), anyInt())).thenReturn(List.of(message));

        assertEquals(1, dispatcher.sweep());

        assertEquals(MessageStatus.FAILED, message.getStatus());
        assertEquals(OutboundDispatcher.WINDOW_CLOSED, message.getErrorCode());
        assertTrue(stub.sent().isEmpty());
    }
}
