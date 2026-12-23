package ai.motoria.postgres;

import ai.motoria.messaging.integration.StubWhatsAppGateway;
import ai.motoria.messaging.service.ConversationService;
import ai.motoria.messaging.service.InboundMessage;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Audit finding 12 with the real transaction manager: the answers of the assistant are sent once the transaction of
 * the inbound message commits, their result is recorded afterwards, and nothing is sent when it rolls back. These
 * tests commit, so they delete their own rows at the end.
 */
@QuarkusTest
@TestProfile(PostgresIt.Profile.class)
@Tag(PostgresIt.TAG)
class WhatsAppOutboundPostgresTest {

    @Inject
    ConversationService conversationService;

    @Inject
    StubWhatsAppGateway gateway;

    @Inject
    EntityManager entityManager;

    @Test
    void theAnswerIsSentAfterTheCommitAndRecordedAsSent() {
        String waId = number();
        int before = gateway.sent().size();
        UUID conversation = null;
        try {
            ConversationService.Received received = conversationService.receive(new InboundMessage(
                    "wamid.it." + UUID.randomUUID(), waId, "Ana", "text", "Hola", Instant.now()));
            conversation = received.conversationId();

            assertEquals(ConversationService.Outcome.STORED, received.outcome());
            assertTrue(gateway.sent().size() > before, "the assistant answered through the gateway");
            List<String> statuses = statuses(conversation);
            assertFalse(statuses.isEmpty());
            assertEquals(List.of("SENT"), statuses.stream().distinct().toList(), "every answer left the queue");
            assertEquals(0L, scalar("SELECT count(*) FROM messaging.message WHERE conversation_id = :id"
                    + " AND direction = 'OUT' AND wa_message_id IS NULL", conversation), "with the id of the gateway");
        } finally {
            delete(conversation);
        }
    }

    @Test
    void nothingIsSentWhenTheTransactionRollsBack() {
        String waId = number();
        int before = gateway.sent().size();

        assertThrows(IllegalStateException.class, () -> QuarkusTransaction.requiringNew().run(() -> {
            conversationService.receive(new InboundMessage("wamid.it." + UUID.randomUUID(), waId, "Ana", "text",
                    "Hola", Instant.now()));
            throw new IllegalStateException("the request fails after the assistant answered");
        }));

        assertEquals(before, gateway.sent().size(), "no message to the customer without its row in the database");
        assertEquals(0L, ((Number) entityManager.createNativeQuery("SELECT count(*) FROM messaging.conversation"
                + " WHERE wa_id = :waId").setParameter("waId", waId).getSingleResult()).longValue());
    }

    private static String number() {
        return "5067" + String.format("%07d", (int) (Math.random() * 10_000_000));
    }

    @SuppressWarnings("unchecked")
    private List<String> statuses(UUID conversation) {
        return QuarkusTransaction.requiringNew().call(() -> (List<String>) entityManager.createNativeQuery(
                        "SELECT status FROM messaging.message WHERE conversation_id = :id AND direction = 'OUT'")
                .setParameter("id", conversation).getResultList());
    }

    private long scalar(String sql, UUID conversation) {
        return QuarkusTransaction.requiringNew().call(() -> ((Number) entityManager.createNativeQuery(sql)
                .setParameter("id", conversation).getSingleResult()).longValue());
    }

    private void delete(UUID conversation) {
        if (conversation == null) {
            return;
        }
        QuarkusTransaction.requiringNew().run(() -> {
            for (String table : List.of("messaging.message", "messaging.conversation_link")) {
                entityManager.createNativeQuery("DELETE FROM " + table + " WHERE conversation_id = :id")
                        .setParameter("id", conversation).executeUpdate();
            }
            entityManager.createNativeQuery("DELETE FROM messaging.conversation WHERE id = :id")
                    .setParameter("id", conversation).executeUpdate();
        });
    }
}
