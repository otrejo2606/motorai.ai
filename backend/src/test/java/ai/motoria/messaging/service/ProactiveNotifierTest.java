package ai.motoria.messaging.service;

import ai.motoria.messaging.domain.Conversation;
import ai.motoria.messaging.domain.MessageAuthor;
import ai.motoria.messaging.repository.ConversationRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-whatsapp-asistente D8: proactive templates only to opted-in numbers, and only when switched on. */
class ProactiveNotifierTest {

    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final ConsentService consents = mock(ConsentService.class);
    private final ConversationService conversationService = mock(ConversationService.class);

    private ProactiveNotifier notifier(boolean enabled) {
        ProactiveNotifier notifier = new ProactiveNotifier();
        notifier.settings = TestSettings.create();
        notifier.settings.notificationsEnabled = enabled;
        notifier.conversations = conversations;
        notifier.consents = consents;
        notifier.conversationService = conversationService;
        return notifier;
    }

    @Test
    void onlyConversationsWithConsentGetTheTemplate() {
        UUID person = UUID.randomUUID();
        Conversation yes = Conversation.open("50688887777", null, person);
        Conversation no = Conversation.open("50677776666", null, person);
        when(conversations.forPerson(person)).thenReturn(List.of(yes, no));
        when(consents.optedIn("50688887777")).thenReturn(true);

        int sent = notifier(true).send(person, TemplateKey.VERIFICATION_UPDATE, "Su verificación VER-ABCDE está lista");

        assertEquals(1, sent);
        verify(conversationService).sendTemplate(eq(yes), eq(TemplateKey.VERIFICATION_UPDATE),
                eq(List.of("Su verificación VER-ABCDE está lista")), eq(MessageAuthor.SYSTEM), eq(null),
                any(Instant.class));
        verify(conversationService, never()).sendTemplate(eq(no), any(), any(), any(), any(), any());
    }

    @Test
    void offByDefaultAndOnlyForVerificationAndCoverage() {
        notifier(false).onNotified(new ai.motoria.common.signal.PersonNotifiedSignal(UUID.randomUUID(),
                "VERIFICATION_ORDER", "x", null));
        verify(conversations, never()).forPerson(any());
        assertEquals(Optional.of(TemplateKey.VERIFICATION_UPDATE), ProactiveNotifier.templateFor("VERIFICATION_ORDER"));
        assertEquals(Optional.of(TemplateKey.COVERAGE_UPDATE), ProactiveNotifier.templateFor("COVERAGE"));
        assertEquals(Optional.empty(), ProactiveNotifier.templateFor("WHATSAPP_HANDOFF"));
        assertEquals(Optional.empty(), ProactiveNotifier.templateFor("PRICE_DROP"));
    }
}
