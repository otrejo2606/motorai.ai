package ai.motoria.notary.service;

import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.notary.domain.TransferRequest;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * Notices to the parties at each change of the file (add-modulo-notarios): inbox and e-mail through the notification
 * module. Plain Spanish text in «usted»; no amounts beyond what the party pays, no identity numbers.
 */
@ApplicationScoped
public class CaseNotifier {

    @Inject
    NotificationPort notificationPort;

    public void parties(TransferRequest transfer, String title, String body) {
        notify(transfer.getSellerId(), transfer, title, body);
        notify(transfer.getBuyerId(), transfer, title, body);
    }

    public void notary(TransferRequest transfer, String title, String body) {
        if (transfer.getNotaryUserId() != null) {
            notificationPort.notify(transfer.getNotaryUserId(), NotificationType.NOTARY_CASE, cut(title, 160),
                    cut(body, 600), "/notary/cases/" + transfer.getId());
        }
    }

    private void notify(UUID userId, TransferRequest transfer, String title, String body) {
        if (userId == null) {
            // add-tramite-notarial-externo: a party that has not entered the file yet has no inbox.
            return;
        }
        notificationPort.notify(userId, NotificationType.NOTARY_CASE, cut(title, 160), cut(body, 600),
                "/transfers/" + transfer.getId() + "/review");
    }

    static String label(TransferRequest transfer) {
        return transfer.getCaseNumber() == null ? "su traspaso" : "el traspaso " + transfer.getCaseNumber();
    }

    private static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }
}
