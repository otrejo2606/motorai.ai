package ai.motoria.garage.repository;

import ai.motoria.garage.domain.ReminderConsent;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/** Persistence only. */
@ApplicationScoped
public class ReminderConsentRepository implements PanacheRepositoryBase<ReminderConsent, UUID> {

    public boolean granted(UUID userId) {
        return findByIdOptional(userId).map(ReminderConsent::isGranted).orElse(false);
    }
}
