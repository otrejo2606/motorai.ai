package ai.motoria.messaging.service;

import ai.motoria.messaging.domain.Conversation;
import ai.motoria.messaging.domain.Message;
import ai.motoria.messaging.domain.MessageStatus;
import ai.motoria.messaging.domain.MessageType;
import ai.motoria.messaging.integration.WhatsAppGateway;
import ai.motoria.messaging.integration.WhatsAppSendException;
import ai.motoria.messaging.repository.ConversationRepository;
import ai.motoria.messaging.repository.MessageRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Sends the outbound WhatsApp messages after the transaction that stored them commits (audit finding 12). Before, the
 * call to Meta ran inside the transaction of the inbound message: a database connection and the row lock of the
 * conversation were held during the HTTP call, and a rollback after the call left a message sent to the customer that
 * Motoria had no record of.
 * <p>
 * The message is stored QUEUED by {@link ConversationService}; once that commits, the call to the gateway runs with no
 * transaction open and a short one records the result (SENT with the id of Meta, or FAILED with its code). A message
 * that stays QUEUED (the process stopped between the commit and the call) is picked up by {@link #sweep()}: a free text
 * is sent while the 24-hour window is open; a template cannot be rebuilt from the stored row and is marked FAILED, so
 * the backoffice sees it was not sent.
 */
@ApplicationScoped
public class OutboundDispatcher {

    static final String NOT_SENT = "NOT_SENT";
    static final String WINDOW_CLOSED = "WINDOW_CLOSED";

    /**
     * A stored outbound message waiting for its commit.
     *
     * @param template the template to send; null for a free text ({@code body})
     */
    public record Queued(UUID messageId, UUID conversationId, String waId, String body,
                         WhatsAppGateway.TemplateMessage template) {
    }

    @Inject
    WhatsAppGateway gateway;

    @Inject
    MessageRepository messages;

    @Inject
    ConversationRepository conversations;

    @ConfigProperty(name = "motoria.whatsapp.jobs.enabled", defaultValue = "true")
    boolean jobsEnabled = true;

    /** A QUEUED message older than this was not sent by its own request. */
    @ConfigProperty(name = "motoria.whatsapp.outbound.stale-after", defaultValue = "PT2M")
    Duration staleAfter = Duration.ofMinutes(2);

    @ConfigProperty(name = "motoria.whatsapp.outbound.sweep-batch", defaultValue = "50")
    int sweepBatch = 50;

    /** Runs a piece of work in its own transaction (replaced in the unit tests, which have no container). */
    Consumer<Runnable> inNewTransaction = work -> QuarkusTransaction.requiringNew().run(work);

    void onQueued(@Observes(during = TransactionPhase.AFTER_SUCCESS) Queued queued) {
        try {
            deliver(queued);
        } catch (RuntimeException exception) {
            // The message stays QUEUED and the sweep takes it; the request that queued it already committed.
            Log.warnv("whatsapp.dispatch.error message={0} error={1}", queued.messageId(),
                    exception.getClass().getSimpleName());
        }
    }

    /** The call to the gateway, with no transaction open, and then its result in a short transaction. */
    void deliver(Queued queued) {
        String providerMessageId = null;
        String failure = null;
        try {
            providerMessageId = (queued.template() == null
                    ? gateway.sendText(queued.waId(), queued.body())
                    : gateway.sendTemplate(queued.waId(), queued.template())).providerMessageId();
        } catch (WhatsAppSendException exception) {
            failure = exception.code() == null ? NOT_SENT : exception.code();
            Log.warnv("whatsapp.send.failed conversation={0} template={1} code={2}", queued.conversationId(),
                    queued.template() == null ? "-" : queued.template().name(), failure);
        }
        record(queued.messageId(), providerMessageId, failure);
    }

    private void record(UUID messageId, String providerMessageId, String failure) {
        inNewTransaction.accept(() -> {
            Message message = messages.findById(messageId, LockModeType.PESSIMISTIC_WRITE);
            if (message == null || message.getStatus() != MessageStatus.QUEUED) {
                return;
            }
            Instant now = Instant.now();
            if (failure == null) {
                message.accepted(providerMessageId, now);
            } else {
                message.failed(failure, now);
            }
        });
    }

    @Scheduled(every = "{motoria.whatsapp.outbound.sweep-every:1m}", delayed = "1m", identity = "whatsapp-outbound-sweep",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduledSweep() {
        if (!jobsEnabled) {
            return;
        }
        try {
            sweep();
        } catch (RuntimeException exception) {
            Log.warnv("whatsapp.sweep.error error={0}", exception.getClass().getSimpleName());
        }
    }

    /** @return messages taken out of QUEUED (sent or marked as failed) */
    int sweep() {
        Instant now = Instant.now();
        java.util.List<Queued> toSend = new java.util.ArrayList<>();
        int[] closed = {0};
        inNewTransaction.accept(() -> {
            for (Message message : messages.staleQueued(now.minus(staleAfter), sweepBatch)) {
                Conversation conversation = conversations.findById(message.getConversationId());
                if (message.getType() != MessageType.TEXT || conversation == null) {
                    message.failed(NOT_SENT, now);
                    closed[0]++;
                } else if (!conversation.windowOpen(now)) {
                    message.failed(WINDOW_CLOSED, now);
                    closed[0]++;
                } else {
                    toSend.add(new Queued(message.getId(), conversation.getId(), conversation.getWaId(),
                            message.getBody(), null));
                }
            }
        });
        toSend.forEach(this::deliver);
        int total = closed[0] + toSend.size();
        if (total > 0) {
            Log.infov("whatsapp.sweep sent={0} closed={1}", toSend.size(), closed[0]);
        }
        return total;
    }
}
