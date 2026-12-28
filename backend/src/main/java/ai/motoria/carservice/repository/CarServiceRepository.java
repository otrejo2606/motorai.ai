package ai.motoria.carservice.repository;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.domain.ServiceStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Persistence only. Queries use fixed fragments with parameters.
 */
@ApplicationScoped
public class CarServiceRepository implements PanacheRepositoryBase<CarService, UUID> {

    private static final Sort ORDER = Sort.ascending("sortOrder").and("title");

    public List<CarService> active(ServiceCategory category) {
        return list("category = ?1 and status = ?2", ORDER, category, ServiceStatus.ACTIVE);
    }

    public List<CarService> allActive() {
        return list("status", ORDER, ServiceStatus.ACTIVE);
    }

    public List<CarService> ofPartners(Collection<UUID> partnerIds) {
        if (partnerIds.isEmpty()) {
            return List.of();
        }
        return list("partnerId in ?1", ORDER, List.copyOf(partnerIds));
    }

    public List<CarService> byIds(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return list("id in ?1", List.copyOf(ids));
    }

    public List<CarService> all() {
        return listAll(ORDER);
    }
}
