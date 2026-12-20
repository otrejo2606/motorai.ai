package ai.motoria.messaging.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.CoverageCaseLookupPort;
import ai.motoria.common.port.VerificationOrderingPort;
import ai.motoria.common.port.VerificationOrderingPort.OrderStatus;
import ai.motoria.common.port.VerificationOrderingPort.PlacedOrder;
import ai.motoria.common.port.VerificationOrderingPort.Price;
import ai.motoria.messaging.domain.ConsentSource;
import ai.motoria.messaging.domain.Conversation;
import ai.motoria.messaging.domain.ConversationLink;
import ai.motoria.messaging.domain.ConversationState;
import ai.motoria.messaging.domain.LinkKind;
import ai.motoria.messaging.repository.ConversationLinkRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-whatsapp-asistente D7: the assistant places a verification order with the portal rules, reads statuses only for
 * the owner of the number, answers the frequent questions and hands off to a person.
 */
class WhatsAppAssistantTest {

    private final VerificationOrderingPort verifications = mock(VerificationOrderingPort.class);
    private final CoverageCaseLookupPort coverage = mock(CoverageCaseLookupPort.class);
    private final ConversationLinkRepository links = mock(ConversationLinkRepository.class);
    private final ConsentService consents = mock(ConsentService.class);
    private final HandoffNotifier handoff = mock(HandoffNotifier.class);
    private final Instant now = Instant.parse("2026-12-20T15:00:00Z");
    private WhatsAppAssistant assistant;
    private Conversation conversation;

    @BeforeEach
    void setUp() {
        assistant = new WhatsAppAssistant();
        assistant.classifier = new RuleIntentClassifier();
        assistant.texts = new AssistantTexts();
        assistant.verifications = verifications;
        assistant.coverage = coverage;
        assistant.links = links;
        assistant.consents = consents;
        assistant.handoffNotifier = handoff;
        assistant.settings = TestSettings.create();
        when(verifications.price("BASIC")).thenReturn(Optional.of(new Price(new BigDecimal("29"), "USD")));
        when(verifications.price("FULL")).thenReturn(Optional.of(new Price(new BigDecimal("99"), "USD")));
        conversation = Conversation.open("50688887777", "Ana Mora", null);
        conversation.inbound(now, null);
    }

    private List<String> say(String text) {
        return assistant.reply(conversation, text, now);
    }

    @Test
    void greetsByNameAndShowsTheMenu() {
        List<String> replies = say("Hola");
        assertEquals(2, replies.size());
        assertTrue(replies.get(0).startsWith("¡Hola, Ana!"));
        assertTrue(replies.get(1).contains("1. Verificar un carro"));
    }

    @Test
    void verifyingACarCreatesAPendingOrderAndRepliesWithThePaymentLink() {
        UUID orderId = UUID.randomUUID();
        when(verifications.place(any(), anyString(), anyString(), anyString(), anyString(), anyBoolean()))
                .thenReturn(new PlacedOrder(orderId, "VER-ABCDE", "BCD123", "BASIC", new BigDecimal("29"), "USD",
                        "https://pay.example/checkout/1"));

        assertTrue(say("1").get(0).contains("placa"));
        assertTrue(say("bcd 123").get(0).contains("US$29"));
        assertTrue(say("1").get(0).contains("nombre completo"));
        String summary = say("Ana Mora Solís").get(0);
        assertTrue(summary.contains("BCD123") && summary.contains("Expediente digital") && summary.contains("US$29"));
        List<String> done = say("sí");

        verify(verifications).place(conversation.getId(), "BCD123", "BASIC", "Ana Mora Solís", "+50688887777", false);
        assertTrue(done.get(0).contains("VER-ABCDE"));
        assertTrue(done.get(0).contains("https://pay.example/checkout/1"));
        assertTrue(done.get(1).contains("ALTA"), "asks for the consent to proactive notices");
        ArgumentCaptor<ConversationLink> link = ArgumentCaptor.forClass(ConversationLink.class);
        verify(links).persist(link.capture());
        assertEquals(LinkKind.VERIFICATION_ORDER, link.getValue().getKind());
        assertEquals(orderId, link.getValue().getRefId());
        assertNull(conversation.getBotFlow());
    }

    @Test
    void theFullReviewNeedsTheOwnersAgreementAndALinkedAccountIsTheRequester() {
        UUID user = UUID.randomUUID();
        conversation = Conversation.open("50688887777", null, user);
        conversation.inbound(now, null);
        when(verifications.place(any(), anyString(), anyString(), anyString(), anyString(), anyBoolean()))
                .thenReturn(new PlacedOrder(UUID.randomUUID(), "VER-ABCDE", "123456", "FULL", new BigDecimal("99"),
                        "USD", null));
        when(consents.optedIn("50688887777")).thenReturn(true);

        say("Quiero verificar un carro");
        say("123456");
        assertTrue(say("2").get(0).contains("propietario"));
        assertTrue(say("no").get(0).contains("expediente digital"));
        say("evaluación completa");
        say("si");
        say("Juan Pérez");
        List<String> done = say("confirmo");

        verify(verifications).place(user, "123456", "FULL", "Juan Pérez", "+50688887777", true);
        assertTrue(done.get(0).contains("https://motoria.cr/mis-verificaciones"), "no checkout: the portal link");
        assertEquals(1, done.size(), "already opted in: no consent question");
    }

    @Test
    void thePrefilledMessageOfThePortalSkipsTheKnownSteps() {
        List<String> replies = say("Hola Motoria, quiero solicitar el Expediente digital de este vehículo.\nPlaca: BCD123");
        assertTrue(replies.get(0).contains("nombre completo"));
        assertEquals(WhatsAppAssistant.FLOW_NAME, conversation.getBotFlow());
    }

    @Test
    void aRefusedOrderExplainsWhy() {
        when(verifications.place(any(), anyString(), anyString(), anyString(), anyString(), anyBoolean()))
                .thenThrow(new BusinessRuleException("VERIFICATION_TOO_MANY_OPEN", "Too many"));
        say("1");
        say("BCD123");
        say("1");
        say("Ana Mora");
        List<String> replies = say("sí");
        assertTrue(replies.get(0).contains("mis-verificaciones"));
        assertNull(conversation.getBotFlow());
        verify(links, never()).persist(any(ConversationLink.class));
    }

    @Test
    void withoutPricesOrPaymentsTheOrderIsNotOffered() {
        when(verifications.price(anyString())).thenReturn(Optional.empty());
        assertTrue(say("verificar").get(0).contains("/verificar"));
        assertNull(conversation.getBotFlow());
    }

    @Test
    void theStatusByCodeIsGivenOnlyToTheOwnerOfTheNumber() {
        UUID orderId = UUID.randomUUID();
        when(verifications.findByCode("VER-ABCDE")).thenReturn(Optional.of(new OrderStatus(orderId, "VER-ABCDE",
                "BCD123", "BASIC", "PENDING_PAYMENT", UUID.randomUUID(), "8888-7777", "https://pay.example/1", now)));
        List<String> replies = say("estado de VER-ABCDE");
        assertTrue(replies.get(0).contains("esperando el pago"));
        assertTrue(replies.get(1).contains("https://pay.example/1"));

        when(verifications.findByCode("VER-FGHJK")).thenReturn(Optional.of(new OrderStatus(UUID.randomUUID(),
                "VER-FGHJK", "XYZ987", "BASIC", "DELIVERED", UUID.randomUUID(), "+506 7000 0000", null, now)));
        assertTrue(say("VER-FGHJK").get(0).contains("No encontramos VER-FGHJK"));
    }

    @Test
    void coverageRequestsAndClaimsOfTheLinkedAccount() {
        UUID user = UUID.randomUUID();
        conversation = Conversation.open("50688887777", null, user);
        conversation.inbound(now, null);
        UUID claimId = UUID.randomUUID();
        when(coverage.findByCode("MOT-A-7K3PQ")).thenReturn(Optional.of(new CoverageCaseLookupPort.CaseStatus(
                CoverageCaseLookupPort.CaseKind.CLAIM, claimId, "MOT-A-7K3PQ", null, "DIAGNOSIS",
                "En diagnóstico en el taller", user, now)));

        assertTrue(say("2").get(0).contains("MOT-A-XXXXX"));
        assertTrue(say("mot-a-7k3pq").get(0).contains("En diagnóstico en el taller"));
        ArgumentCaptor<ConversationLink> link = ArgumentCaptor.forClass(ConversationLink.class);
        verify(links).persist(link.capture());
        assertEquals(LinkKind.CLAIM, link.getValue().getKind());
    }

    @Test
    void askingForAPersonHandsOff() {
        assertTrue(say("Quiero hablar con un asesor").get(0).contains("persona"));
        assertEquals(ConversationState.HUMAN, conversation.getState());
        verify(handoff).handedOff(eq(conversation), anyString());
    }

    @Test
    void notUnderstandingTwiceInARowHandsOff() {
        assertTrue(say("asdf").get(0).contains("no le entendí"));
        assertEquals(ConversationState.BOT, conversation.getState());
        List<String> second = say("qwerty");
        assertEquals(ConversationState.HUMAN, conversation.getState());
        assertTrue(second.get(0).contains("persona"));
    }

    @Test
    void understandingResetsTheCount() {
        say("asdf");
        say("precios");
        say("qwerty");
        assertEquals(ConversationState.BOT, conversation.getState());
    }

    @Test
    void consentIsRecordedAndRevokedByKeyword() {
        assertTrue(say("ALTA").get(0).contains("avisos"));
        verify(consents).record(eq("50688887777"), eq(null), eq(true), eq(ConsentSource.WHATSAPP), anyString(), eq(now));
        say("baja");
        verify(consents).record(eq("50688887777"), eq(null), eq(false), eq(ConsentSource.WHATSAPP), anyString(), eq(now));
    }

    @Test
    void frequentQuestionsAndMedia() {
        assertTrue(say("precios").get(0).contains("US$99"));
        assertTrue(say("¿qué revisan?").get(0).contains("Registro Nacional"));
        assertTrue(say("garantía").get(0).contains("Garantía"));
        assertTrue(say("sello").get(0).contains("https://motoria.cr/carros"));
        assertTrue(assistant.reply(conversation, null, now).get(0).contains("texto"));
    }

    @Test
    void cancelLeavesTheFlow() {
        say("1");
        List<String> replies = say("cancelar");
        assertTrue(replies.get(0).contains("No se creó ninguna orden"));
        assertNull(conversation.getBotFlow());
    }

    @Test
    void plateHelpers() {
        assertEquals("BCD123", Plates.fromChat("bcd 123"));
        assertEquals("BCD123", Plates.fromChat("la placa es BCD123"));
        assertEquals("BCD-123", Plates.prefilled("Placa: bcd-123"));
        assertEquals("BASIC", WhatsAppAssistant.level("expediente digital"));
        assertEquals("FULL", WhatsAppAssistant.level("La completa"));
        assertNull(WhatsAppAssistant.level("tal vez"));
        assertEquals("US$1,250.5", WhatsAppAssistant.money(new Price(new BigDecimal("1250.50"), "USD")));
    }
}
