package ai.motoria.messaging.service;

import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.messaging.domain.Conversation;
import ai.motoria.messaging.domain.WaIds;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * Tells the backoffice that a conversation waits for a person (add-whatsapp-asistente, design D4): the WhatsApp page
 * shows it in «Sin asignar» and, when configured, the operators get a notice in their inbox (and e-mail). The notice
 * carries only the masked number, never the text of the customer.
 */
@ApplicationScoped
public class HandoffNotifier {

    @Inject
    NotificationPort notificationPort;

    @Inject
    WhatsAppSettings settings;

    public void handedOff(Conversation conversation, String reason) {
        Log.infov("whatsapp.conversation.handoff conversation={0}", conversation.getId());
        for (UUID operator : settings.handoffNotifyUserIds()) {
            notificationPort.notify(operator, NotificationType.WHATSAPP_HANDOFF,
                    "Una conversación de WhatsApp espera a una persona",
                    "El cliente " + WaIds.masked(conversation.getWaId()) + " necesita atención (" + reason
                            + "). Ábrala en el backoffice, sección WhatsApp.", null);
        }
    }
}
