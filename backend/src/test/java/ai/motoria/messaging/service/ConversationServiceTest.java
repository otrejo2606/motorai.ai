package ai.motoria.messaging.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.UserLookupPort;
import ai.motoria.messaging.domain.Conversation;
import ai.motoria.messaging.domain.ConversationState;
import ai.motoria.messaging.domain.Message;
import ai.motoria.messaging.domain.MessageAuthor;
import ai.motoria.messaging.domain.MessageStatus;
import ai.motoria.messaging.domain.MessageType;
import ai.motoria.messaging.exception.WhatsAppErrorCodes;
import ai.motoria.messaging.integration.StubWhatsAppGateway;
import ai.motoria.messaging.integration.WebhookPayloads;
import ai.motoria.messaging.integration.WhatsAppGateway;
import ai.motoria.messaging.integration.WhatsAppSendException;
import ai.motoria.messaging.repository.ConversationLinkRepository;
import ai.motoria.messaging.repository.ConversationRepository;
import ai.motoria.messaging.repository.MessageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-whatsapp-asistente D2-D5: idempotent inbound messages, the assistant only answers while it has the
 * conversation, free text only within the 24-hour window and templates outside it.
 */
class ConversationServiceTest {

    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final ConversationLinkRepository links = mock(ConversationLinkRepository.class);
    private final WhatsAppAssistant assistant = mock(WhatsAppAssistant.class);
    private final ConsentService consents = mock(ConsentService.class);
    private final UserLookupPort users = mock(UserLookupPort.class);
    private final StubWhatsAppGateway stub = new StubWhatsAppGateway();
    private ConversationService service;

    @BeforeEach
    void setUp() {
        service = new ConversationService();
        service.conversations = conversations;
        service.messages = messages;
        service.links = links;
        service.gateway = stub;
        service.assistant = assistant;
        service.consents = consents;
        service.userLookup = users;
        service.settings = TestSettings.create();
        TemplateRegistry registry = new TemplateRegistry();
        registry.settings = service.settings;
        service.templates = registry;
        when(users.findUserIdByPhone(anyString())).thenReturn(Optional.empty());
        when(links.forConversation(any())).thenReturn(List.of());
        when(messages.timeline(any(), any(Integer.class))).thenReturn(List.of());
    }

    private InboundMessage inbound(String id, String text) {
        return new InboundMessage(id, "50688887777", "Ana", "text", text, Instant.now());
    }

    @Test
    void aNewNumberOpensAConversationAndTheAssistantAnswers() {
        UUID user = UUID.randomUUID();
        when(conversations.findByWaIdForUpdate("50688887777")).thenReturn(Optional.empty());
        when(users.findUserIdByPhone("50688887777")).thenReturn(Optional.of(user));
        when(assistant.reply(any(), eq("Hola"), any())).thenReturn(List.of("¡Hola!", "Menú"));

        ConversationService.Received received = service.receive(inbound("wamid.1", "Hola"));

        assertEquals(ConversationService.Outcome.STORED, received.outcome());
        ArgumentCaptor<Conversation> conversation = ArgumentCaptor.forClass(Conversation.class);
        verify(conversations).persist(conversation.capture());
        assertEquals(user, conversation.getValue().getUserId());
        assertTrue(conversation.getValue().windowOpen(Instant.now()));
        assertEquals(2, stub.sent().size());
        assertEquals("¡Hola!", stub.sent().get(0).body());
    }

    @Test
    void aRepeatedDeliveryChangesNothing() {
        when(messages.existsByWaMessageId("wamid.1")).thenReturn(true);

        ConversationService.Received received = service.receive(inbound("wamid.1", "Hola"));

        assertEquals(ConversationService.Outcome.DUPLICATE, received.outcome());
        verify(messages, never()).persist(any(Message.class));
        verify(assistant, never()).reply(any(), any(), any());
        assertTrue(stub.sent().isEmpty());
    }

    @Test
    void withAnOperatorTheAssistantStaysSilent() {
        Conversation conversation = Conversation.open("50688887777", null, null);
        conversation.handOff("Pidió una persona", Instant.now());
        when(conversations.findByWaIdForUpdate("50688887777")).thenReturn(Optional.of(conversation));

        service.receive(inbound("wamid.2", "¿Hay alguien?"));

        verify(messages).persist(any(Message.class));
        verify(assistant, never()).reply(any(), any(), any());
        assertTrue(stub.sent().isEmpty());
    }

    @Test
    void freeTextIsRefusedOutsideTheWindowButATemplateIsSent() {
        Conversation conversation = Conversation.open("50688887777", "Ana Mora", null);
        conversation.inbound(Instant.now().minus(Duration.ofHours(25)), null);
        Instant now = Instant.now();

        BusinessRuleException refused = assertThrows(BusinessRuleException.class,
                () -> service.sendText(conversation, "Hola", MessageAuthor.OPERATOR, "op", now));
        assertEquals(WhatsAppErrorCodes.WHATSAPP_WINDOW_CLOSED, refused.getCode());
        assertTrue(stub.sent().isEmpty());

        Message template = service.sendTemplate(conversation, TemplateKey.REOPEN, List.of("Ana"), MessageAuthor.OPERATOR,
                "op", now);
        assertEquals(MessageType.TEMPLATE, template.getType());
        assertEquals("motoria_retomar_conversacion", template.getTemplateName());
        assertEquals(MessageStatus.SENT, template.getStatus());
        assertEquals("motoria_retomar_conversacion", stub.sent().get(0).template());
    }

    @Test
    void anOperatorReplyIsRefusedOutsideTheWindowAndTakesOverInside() {
        Conversation old = Conversation.open("50688887777", null, null);
        old.inbound(Instant.now().minus(Duration.ofDays(2)), null);
        when(conversations.findForUpdate(old.getId())).thenReturn(Optional.of(old));
        assertThrows(BusinessRuleException.class, () -> service.reply(old.getId(), "Hola", "op-1"));

        Conversation open = Conversation.open("50688887778", null, null);
        open.inbound(Instant.now().minusSeconds(60), null);
        when(conversations.findForUpdate(open.getId())).thenReturn(Optional.of(open));
        service.reply(open.getId(), " Con gusto le ayudo ", "op-1");
        assertEquals(ConversationState.HUMAN, open.getState());
        assertEquals("op-1", open.getAssignedTo());
        assertEquals("Con gusto le ayudo", stub.sent().get(0).body());

        BusinessRuleException other = assertThrows(BusinessRuleException.class,
                () -> service.reply(open.getId(), "Hola", "op-2"));
        assertEquals(WhatsAppErrorCodes.WHATSAPP_NOT_ASSIGNED, other.getCode());
    }

    @Test
    void theReopenTemplateIsOnlyForAClosedWindow() {
        Conversation open = Conversation.open("50688887777", null, null);
        open.inbound(Instant.now().minusSeconds(60), null);
        when(conversations.findForUpdate(open.getId())).thenReturn(Optional.of(open));
        assertThrows(BusinessRuleException.class, () -> service.sendReopenTemplate(open.getId(), "op"));
    }

    @Test
    void aGatewayFailureIsStoredAsFailed() {
        WhatsAppGateway failing = mock(WhatsAppGateway.class);
        when(failing.sendText(anyString(), anyString())).thenThrow(new WhatsAppSendException("131047", "refused"));
        service.gateway = failing;
        Conversation conversation = Conversation.open("50688887777", null, null);
        conversation.inbound(Instant.now(), null);

        Message message = service.sendText(conversation, "Hola", MessageAuthor.BOT, null, Instant.now());

        assertEquals(MessageStatus.FAILED, message.getStatus());
        assertEquals("131047", message.getErrorCode());
    }

    @Test
    void statusUpdatesMoveTheOutboundMessage() {
        Message message = Message.outbound(UUID.randomUUID(), MessageType.TEXT, MessageAuthor.BOT, "Hola", null, null,
                Instant.now());
        message.accepted("wamid.9", Instant.now());
        when(messages.findByWaMessageIdForUpdate("wamid.9")).thenReturn(Optional.of(message));

        assertTrue(service.applyStatus(new WebhookPayloads.StatusUpdate("wamid.9", "delivered", "506", null, Instant.now())));
        assertEquals(MessageStatus.DELIVERED, message.getStatus());
        assertFalse(service.applyStatus(new WebhookPayloads.StatusUpdate("wamid.9", "sent", "506", null, Instant.now())));
        assertFalse(service.applyStatus(new WebhookPayloads.StatusUpdate("wamid.9", "deleted", "506", null, Instant.now())));
        assertFalse(service.applyStatus(new WebhookPayloads.StatusUpdate("wamid.x", "read", "506", null, Instant.now())));
    }

    @Test
    void theSimulatorOnlyWorksWithTheStubGateway() {
        service.settings.gateway = "cloud-api";
        assertThrows(NotFoundException.class, () -> service.simulate("88887777", "Ana", "Hola", "op"));
    }

    @Test
    void invalidSendersAreIgnored() {
        assertEquals(ConversationService.Outcome.IGNORED,
                service.receive(new InboundMessage("wamid.3", "12", null, "text", "Hola", Instant.now())).outcome());
        verify(messages, never()).persist(any(Message.class));
        verify(assistant, never()).reply(any(), any(), any());
        assertTrue(stub.sent().isEmpty());
    }

    @Test
    void aFailingAssistantHandsOffAndStillAnswers() {
        Conversation conversation = Conversation.open("50688887777", null, null);
        when(conversations.findByWaIdForUpdate("50688887777")).thenReturn(Optional.of(conversation));
        when(assistant.reply(any(), any(), any())).thenThrow(new IllegalStateException("boom"));

        service.receive(inbound("wamid.4", "Hola"));

        assertEquals(ConversationState.HUMAN, conversation.getState());
        assertEquals(ConversationService.ASSISTANT_FAILED, stub.sent().get(0).body());
    }
}
