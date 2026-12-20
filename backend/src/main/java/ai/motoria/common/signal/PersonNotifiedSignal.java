package ai.motoria.common.signal;

import java.util.UUID;

/**
 * In-process CDI event fired by the notification module in the transaction that adds a notice to a person's inbox
 * (add-whatsapp-asistente, design D8). Observers that talk to the outside world must observe it after the commit.
 *
 * @param type  name of {@code NotificationPort.NotificationType}
 * @param title plain Spanish text, at most 160 characters
 * @param link  portal path or null
 */
public record PersonNotifiedSignal(UUID userId, String type, String title, String link) {
}
