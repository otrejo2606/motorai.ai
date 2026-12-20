package ai.motoria.messaging.service;

import ai.motoria.common.signal.PersonNotifiedSignal;
import ai.motoria.messaging.domain.Conversation;
import ai.motoria.messaging.domain.MessageAuthor;
import ai.motoria.messaging.repository.ConversationRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Proactive WhatsApp notices (add-whatsapp-asistente, design D8). Behind {@code motoria.whatsapp.notifications.enabled}
 * (off by default): after a verification order or a coverage request or claim changes status and its notice is in the
 * person's inbox, each conversation of that person whose number gave its consent gets the approved template. A failure
 * here never affects the change that caused it.
 */
@ApplicationScoped
public class ProactiveNotifier {

    @Inject
    WhatsAppSettings settings;

    @Inject
    ConversationRepository conversations;

    @Inject
    ConsentService consents;

    @Inject
    ConversationService conversationService;

    void onNotified(@Observes(during = TransactionPhase.AFTER_SUCCESS) PersonNotifiedSignal signal) {
        if (!settings.notificationsEnabled()) {
            return;
        }
        Optional<TemplateKey> key = templateFor(signal.type());
        if (key.isEmpty() || signal.userId() == null) {
            return;
        }
        try {
            QuarkusTransaction.requiringNew().run(() -> send(signal.userId(), key.get(), signal.title()));
        } catch (RuntimeException exception) {
            Log.warnv("whatsapp.proactive.failed type={0} error={1}", signal.type(), exception.getClass().getSimpleName());
        }
    }

    /** Sends the template to every opted-in conversation of the person. @return how many were sent */
    int send(UUID personId, TemplateKey key, String title) {
        int sent = 0;
        Instant now = Instant.now();
        for (Conversation conversation : conversations.forPerson(personId)) {
            if (!consents.optedIn(conversation.getWaId())) {
                continue;
            }
            conversationService.sendTemplate(conversation, key, List.of(title), MessageAuthor.SYSTEM, null, now);
            sent++;
        }
        return sent;
    }

    static Optional<TemplateKey> templateFor(String notificationType) {
        if ("VERIFICATION_ORDER".equals(notificationType)) {
            return Optional.of(TemplateKey.VERIFICATION_UPDATE);
        }
        if ("COVERAGE".equals(notificationType)) {
            return Optional.of(TemplateKey.COVERAGE_UPDATE);
        }
        return Optional.empty();
    }
}
