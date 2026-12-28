package ai.motoria.messaging.service;

import ai.motoria.common.port.WhatsAppNoticePort;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.UUID;

/**
 * Implementation of {@link WhatsAppNoticePort} (add-mi-garaje). Reuses the proactive path of add-whatsapp-asistente
 * (design D8): the approved template goes only to the person's conversations whose number gave its consent, and only
 * while {@code motoria.whatsapp.notifications.enabled} is on; otherwise the outcome is only recorded by the caller. Runs
 * in its own transaction so a failure never undoes the caller's work (the inbox notice).
 */
@ApplicationScoped
public class WhatsAppNoticePortAdapter implements WhatsAppNoticePort {

    @Inject
    WhatsAppSettings settings;

    @Inject
    ProactiveNotifier proactiveNotifier;

    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Outcome send(UUID userId, Notice notice, String text) {
        if (!settings.notificationsEnabled()) {
            Log.infov("whatsapp.notice.recorded notice={0} outcome=DISABLED", notice);
            return Outcome.DISABLED;
        }
        if (userId == null) {
            return Outcome.NO_CONSENT;
        }
        int sent = proactiveNotifier.send(userId, template(notice), text);
        Log.infov("whatsapp.notice.sent notice={0} conversations={1}", notice, sent);
        return sent > 0 ? Outcome.SENT : Outcome.NO_CONSENT;
    }

    static TemplateKey template(Notice notice) {
        return switch (notice) {
            case INSURANCE_RENEWAL -> TemplateKey.INSURANCE_RENEWAL;
        };
    }
}
