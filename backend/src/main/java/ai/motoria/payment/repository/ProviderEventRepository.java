package ai.motoria.payment.repository;

import ai.motoria.payment.domain.ProviderEvent;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class ProviderEventRepository implements PanacheRepositoryBase<ProviderEvent, UUID> {

    public boolean exists(String provider, String eventId) {
        return count("provider = ?1 and eventId = ?2", provider, eventId) > 0;
    }
}
