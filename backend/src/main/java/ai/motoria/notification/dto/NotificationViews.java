package ai.motoria.notification.dto;

import ai.motoria.common.port.NotificationPort.NotificationType;

import java.time.Instant;
import java.util.UUID;

/**
 * Inbox responses (add-captacion-mercado D2).
 */
public final class NotificationViews {

    private NotificationViews() {
    }

    public record Item(UUID id, NotificationType type, String title, String body, String link, Instant createdAt,
                       Instant readAt) {
    }

    public record UnreadCount(long count) {
    }

    public record Preferences(boolean emailEnabled) {
    }

    public record UpdatePreferences(Boolean emailEnabled) {
    }
}
