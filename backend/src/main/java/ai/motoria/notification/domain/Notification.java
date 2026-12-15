package ai.motoria.notification.domain;

import ai.motoria.common.port.NotificationPort.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One entry of a person's inbox (add-captacion-mercado D2). Texts are plain; the link is always a portal path.
 */
@Entity
@Table(name = "notification", schema = "notification")
public class Notification {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 40)
    private NotificationType type;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "body", nullable = false, length = 600)
    private String body;

    @Column(name = "link", length = 300)
    private String link;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "read_at")
    private Instant readAt;

    protected Notification() {
    }

    public static Notification create(UUID userId, NotificationType type, String title, String body, String link,
                                      Instant now) {
        Notification notification = new Notification();
        notification.id = UUID.randomUUID();
        notification.userId = Objects.requireNonNull(userId);
        notification.type = Objects.requireNonNull(type);
        notification.title = limit(clean(title), 160);
        notification.body = limit(clean(body), 600);
        notification.link = safeLink(link);
        notification.createdAt = now;
        return notification;
    }

    /** Only portal paths: never an external address nor a protocol-relative one. */
    public static String safeLink(String link) {
        if (link == null || link.isBlank()) {
            return null;
        }
        String value = link.strip();
        if (!value.startsWith("/") || value.startsWith("//") || value.contains("\\") || value.length() > 300) {
            return null;
        }
        return value;
    }

    private static String clean(String value) {
        String text = Objects.requireNonNull(value).strip();
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (c >= 0x20 || c == '\n') {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }

    public void markRead(Instant now) {
        if (readAt == null) {
            readAt = now;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public String getLink() {
        return link;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReadAt() {
        return readAt;
    }
}
