package ai.motoria.coverage.service;

import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/** Notices to the buyer on every change of their requests, policies, warranties and claims. */
@ApplicationScoped
public class CoverageNotifier {

    static final String LINK = "/mis-respaldos";

    @Inject
    NotificationPort notificationPort;

    public void notify(UUID userId, String title, String body) {
        notificationPort.notify(userId, NotificationType.COVERAGE, cut(title, 160), cut(body, 600), LINK);
    }

    static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max - 3) + "..." : text;
    }
}
