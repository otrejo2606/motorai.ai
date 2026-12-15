package ai.motoria.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * E-mail on or off (add-captacion-mercado D2). Without a row, e-mails are on.
 */
@Entity
@Table(name = "preference", schema = "notification")
public class NotificationPreference {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationPreference() {
    }

    public static NotificationPreference of(UUID userId, boolean emailEnabled, Instant now) {
        NotificationPreference preference = new NotificationPreference();
        preference.userId = userId;
        preference.emailEnabled = emailEnabled;
        preference.updatedAt = now;
        return preference;
    }

    public void change(boolean enabled, Instant now) {
        emailEnabled = enabled;
        updatedAt = now;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isEmailEnabled() {
        return emailEnabled;
    }
}
