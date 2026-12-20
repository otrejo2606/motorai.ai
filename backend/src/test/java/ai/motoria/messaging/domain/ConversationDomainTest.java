package ai.motoria.messaging.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-whatsapp-asistente D3/D4: 24-hour window, states of the conversation and delivery statuses. */
class ConversationDomainTest {

    private final Instant now = Instant.parse("2026-12-20T15:00:00Z");

    @Test
    void theWindowLastsTwentyFourHoursFromTheLastCustomerMessage() {
        assertTrue(CustomerServiceWindow.isOpen(now.minus(Duration.ofHours(23)), now));
        assertFalse(CustomerServiceWindow.isOpen(now.minus(Duration.ofHours(24)), now));
        assertFalse(CustomerServiceWindow.isOpen(null, now));
        assertEquals(now.plus(Duration.ofHours(1)), CustomerServiceWindow.closesAt(now.minus(Duration.ofHours(23)), now));
        assertNull(CustomerServiceWindow.closesAt(now.minus(Duration.ofDays(2)), now));
    }

    @Test
    void anInboundMessageOpensTheWindowAndReopensAClosedConversation() {
        Conversation conversation = Conversation.open("50688887777", "Ana", null);
        assertFalse(conversation.windowOpen(now));
        conversation.close(now.minus(Duration.ofDays(3)));
        assertEquals(ConversationState.CLOSED, conversation.getState());

        conversation.inbound(now.minus(Duration.ofMinutes(5)), "Ana Mora");

        assertEquals(ConversationState.BOT, conversation.getState());
        assertTrue(conversation.windowOpen(now));
        assertEquals("Ana Mora", conversation.getProfileName());
        // An older message delivered late does not move the window back.
        conversation.inbound(now.minus(Duration.ofHours(30)), null);
        assertTrue(conversation.windowOpen(now));
    }

    @Test
    void handOffTakeOverReturnAndClose() {
        Conversation conversation = Conversation.open("50688887777", null, UUID.randomUUID());
        conversation.botStep("VERIFY_PLATE", "plate=X");
        conversation.notUnderstood();

        conversation.handOff("Pidió una persona", now);
        assertEquals(ConversationState.HUMAN, conversation.getState());
        assertNull(conversation.getBotFlow());
        assertEquals(0, conversation.getUnknownCount());

        conversation.takeOver("operator-1", now);
        assertEquals("operator-1", conversation.getAssignedTo());
        conversation.returnToBot();
        assertEquals(ConversationState.BOT, conversation.getState());
        assertNull(conversation.getAssignedTo());
        assertThrows(IllegalStateException.class, conversation::returnToBot);

        conversation.takeOver("operator-2", now);
        assertEquals(ConversationState.HUMAN, conversation.getState());
        conversation.close(now);
        assertThrows(IllegalStateException.class, () -> conversation.takeOver("operator-1", now));
        assertThrows(IllegalStateException.class, () -> conversation.close(now));
    }

    @Test
    void deliveryStatusesOnlyMoveForward() {
        Message message = Message.outbound(UUID.randomUUID(), MessageType.TEXT, MessageAuthor.BOT, "Hola", null, null, now);
        message.accepted("wamid.1", now);
        assertEquals(MessageStatus.SENT, message.getStatus());
        assertTrue(message.moveTo(MessageStatus.READ, null, now));
        assertFalse(message.moveTo(MessageStatus.DELIVERED, null, now));
        assertFalse(message.moveTo(MessageStatus.FAILED, "131047", now));
        assertEquals(MessageStatus.READ, message.getStatus());

        Message other = Message.outbound(UUID.randomUUID(), MessageType.TEXT, MessageAuthor.BOT, "Hola", null, null, now);
        other.accepted("wamid.2", now);
        assertTrue(other.moveTo(MessageStatus.FAILED, "131047", now));
        assertEquals("131047", other.getErrorCode());
        assertFalse(other.moveTo(MessageStatus.DELIVERED, null, now));

        Message inbound = Message.inbound(UUID.randomUUID(), MessageType.TEXT, "Hola", "wamid.3", now);
        assertFalse(inbound.moveTo(MessageStatus.READ, null, now));
        assertThrows(IllegalArgumentException.class, () -> Message.outbound(UUID.randomUUID(), MessageType.TEMPLATE,
                MessageAuthor.SYSTEM, "x", null, null, now));
    }

    @Test
    void phoneNumbersAreNormalizedComparedAndMasked() {
        assertEquals("50688887777", WaIds.normalize("8888-7777", "506"));
        assertEquals("50688887777", WaIds.normalize("+506 8888 7777", "506"));
        assertNull(WaIds.normalize("123", "506"));
        assertTrue(WaIds.samePhone("50688887777", "+506 8888-7777"));
        assertFalse(WaIds.samePhone("50688887777", "88887770"));
        assertEquals("•••••••7777", WaIds.masked("50688887777"));
    }
}
