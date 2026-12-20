package ai.motoria.messaging.service;

import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.messaging.integration.WebhookPayloads;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Processes one verified notification of Meta (add-whatsapp-asistente, design D2): each message in its own
 * transaction, so a failure in one does not lose the others; Meta retries the whole notification and the repeated
 * messages are skipped by their id.
 */
@ApplicationScoped
public class WebhookService {

    @Inject
    ConversationService conversations;

    public record Processed(int stored, int duplicates, int statuses) {
    }

    public Processed process(WebhookPayloads.Batch batch) {
        int stored = 0;
        int duplicates = 0;
        int statuses = 0;
        for (WebhookPayloads.Inbound message : batch.messages()) {
            try {
                ConversationService.Received received = conversations.receive(new InboundMessage(message.messageId(),
                        message.from(), message.profileName(), message.type(), message.text(), message.at()));
                if (received.outcome() == ConversationService.Outcome.STORED) {
                    stored++;
                } else if (received.outcome() == ConversationService.Outcome.DUPLICATE) {
                    duplicates++;
                }
            } catch (RuntimeException exception) {
                if (!UniqueViolations.isUniqueViolation(exception)) {
                    throw exception;
                }
                // The same message arrived twice at the same time; the other delivery stored it.
                duplicates++;
            }
        }
        for (WebhookPayloads.StatusUpdate status : batch.statuses()) {
            if (conversations.applyStatus(status)) {
                statuses++;
            }
        }
        Log.infov("whatsapp.webhook.processed stored={0} duplicates={1} statuses={2}", stored, duplicates, statuses);
        return new Processed(stored, duplicates, statuses);
    }
}
