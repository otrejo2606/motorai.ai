package ai.motoria.garage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Permission of a person to receive the reminders of «Mi Garaje» (Ley 8968): explicit, with the version of the text
 * they accepted and the date; it can be withdrawn at any time. One row per person.
 */
@Entity
@Table(name = "reminder_consent", schema = "garage")
public class ReminderConsent extends AuditableEntity {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "granted", nullable = false)
    private boolean granted;

    @Column(name = "text_version", length = 20)
    private String textVersion;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    protected ReminderConsent() {
    }

    public static ReminderConsent of(UUID userId) {
        ReminderConsent consent = new ReminderConsent();
        consent.userId = Objects.requireNonNull(userId);
        return consent;
    }

    public void grant(String textVersion, Instant now) {
        if (textVersion == null || textVersion.isBlank()) {
            throw new IllegalArgumentException("The version of the accepted text is required");
        }
        this.granted = true;
        this.textVersion = textVersion;
        this.acceptedAt = Objects.requireNonNull(now);
        this.withdrawnAt = null;
    }

    public void withdraw(Instant now) {
        if (granted) {
            this.withdrawnAt = Objects.requireNonNull(now);
        }
        this.granted = false;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isGranted() {
        return granted;
    }

    public String getTextVersion() {
        return textVersion;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }
}
