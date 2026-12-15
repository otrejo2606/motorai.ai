package ai.motoria.notification.repository;

import ai.motoria.notification.domain.Notification;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.UUID;

@ApplicationScoped
public class NotificationRepository implements PanacheRepositoryBase<Notification, UUID> {

    public PanacheQuery<Notification> forUser(UUID userId, boolean unreadOnly) {
        Sort sort = Sort.descending("createdAt");
        return unreadOnly
                ? find("userId = ?1 and readAt is null", sort, userId)
                : find("userId = ?1", sort, userId);
    }

    public long unreadCount(UUID userId) {
        return count("userId = ?1 and readAt is null", userId);
    }

    public int markAllRead(UUID userId, Instant now) {
        return update("readAt = ?1 where userId = ?2 and readAt is null", now, userId);
    }
}
