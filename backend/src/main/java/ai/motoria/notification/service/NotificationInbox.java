package ai.motoria.notification.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.signal.PersonNotifiedSignal;
import ai.motoria.notification.domain.Notification;
import ai.motoria.notification.domain.NotificationPreference;
import ai.motoria.notification.dto.NotificationViews;
import ai.motoria.notification.repository.NotificationPreferenceRepository;
import ai.motoria.notification.repository.NotificationRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/**
 * Inbox of each person (add-captacion-mercado D2). {@link #notify} joins the caller's transaction; the e-mail is sent
 * by {@link NotificationMailer} only if that transaction commits.
 */
@ApplicationScoped
public class NotificationInbox implements NotificationPort {

    private static final int MAX_PAGE = 50;

    @Inject
    NotificationRepository notificationRepository;

    @Inject
    NotificationPreferenceRepository preferenceRepository;

    @Inject
    CurrentUser currentUser;

    @Inject
    Event<NotificationCreated> created;

    @Inject
    Event<PersonNotifiedSignal> personNotified;

    @Override
    @Transactional
    public void notify(UUID userId, NotificationType type, String title, String body, String link,
                       LinkedHashMap<String, String> emailLinks) {
        Notification notification = Notification.create(userId, type, title, body, link, Instant.now());
        notificationRepository.persist(notification);
        created.fire(new NotificationCreated(notification.getId(), userId, notification.getTitle(),
                notification.getBody(), notification.getLink(),
                emailLinks == null ? new LinkedHashMap<>() : new LinkedHashMap<>(emailLinks)));
        // add-whatsapp-asistente D8: other channels (WhatsApp) may follow the notice after the commit.
        personNotified.fire(new PersonNotifiedSignal(userId, type.name(), notification.getTitle(), notification.getLink()));
    }

    @Transactional
    public PageResponse<NotificationViews.Item> list(boolean unreadOnly, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE);
        PanacheQuery<Notification> query = notificationRepository.forUser(currentUser.id(), unreadOnly)
                .page(safePage, safeSize);
        List<NotificationViews.Item> items = query.list().stream().map(NotificationInbox::view).toList();
        return new PageResponse<>(items, safePage, safeSize, query.count());
    }

    @Transactional
    public NotificationViews.UnreadCount unreadCount() {
        return new NotificationViews.UnreadCount(notificationRepository.unreadCount(currentUser.id()));
    }

    @Transactional
    public void markRead(UUID notificationId) {
        Notification notification = notificationRepository.findByIdOptional(notificationId)
                .filter(item -> item.getUserId().equals(currentUser.id()))
                .orElseThrow(() -> new NotFoundException("NOTIFICATION_NOT_FOUND", "Notification not found"));
        notification.markRead(Instant.now());
    }

    @Transactional
    public void markAllRead() {
        notificationRepository.markAllRead(currentUser.id(), Instant.now());
    }

    @Transactional
    public NotificationViews.Preferences preferences() {
        return new NotificationViews.Preferences(preferenceRepository.emailEnabled(currentUser.id()));
    }

    @Transactional
    public NotificationViews.Preferences updatePreferences(boolean emailEnabled) {
        UUID userId = currentUser.id();
        Instant now = Instant.now();
        preferenceRepository.findByIdOptional(userId).ifPresentOrElse(
                preference -> preference.change(emailEnabled, now),
                () -> preferenceRepository.persist(NotificationPreference.of(userId, emailEnabled, now)));
        return new NotificationViews.Preferences(emailEnabled);
    }

    static NotificationViews.Item view(Notification notification) {
        return new NotificationViews.Item(notification.getId(), notification.getType(), notification.getTitle(),
                notification.getBody(), notification.getLink(), notification.getCreatedAt(), notification.getReadAt());
    }

    /** Fired in the caller's transaction; observed after the commit. */
    public record NotificationCreated(UUID notificationId, UUID userId, String title, String body, String link,
                                      LinkedHashMap<String, String> emailLinks) {
    }
}
