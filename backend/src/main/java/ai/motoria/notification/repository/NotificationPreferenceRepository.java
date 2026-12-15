package ai.motoria.notification.repository;

import ai.motoria.notification.domain.NotificationPreference;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class NotificationPreferenceRepository implements PanacheRepositoryBase<NotificationPreference, UUID> {

    public boolean emailEnabled(UUID userId) {
        return findByIdOptional(userId).map(NotificationPreference::isEmailEnabled).orElse(true);
    }
}
