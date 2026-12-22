package ai.motoria.carservice.repository;

import ai.motoria.carservice.domain.ServiceSettings;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Persistence only: the single row of the parameters.
 */
@ApplicationScoped
public class ServiceSettingsRepository implements PanacheRepositoryBase<ServiceSettings, Short> {

    public ServiceSettings current() {
        ServiceSettings settings = findById(ServiceSettings.ID);
        return settings != null ? settings : ServiceSettings.defaults();
    }
}
