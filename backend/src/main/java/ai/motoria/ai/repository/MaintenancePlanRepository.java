package ai.motoria.ai.repository;

import ai.motoria.ai.domain.MaintenancePlan;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Persistence only, fixed JPQL with named parameters. Lookups served by {@code ix_maintenance_plan_model} and
 * {@code ix_maintenance_plan_size} (V123), partial on {@code active}.
 */
@ApplicationScoped
public class MaintenancePlanRepository implements PanacheRepositoryBase<MaintenancePlan, UUID> {

    private static final Sort NEWEST = Sort.descending("createdAt").and("id");

    /** Active lines of a brand and model (any year: the caller filters with {@link MaintenancePlan#covers}). */
    public List<MaintenancePlan> ofModel(String countryCode, String brand, String model) {
        if (brand == null || model == null) {
            return List.of();
        }
        return list("countryCode = :country and lower(brand) = :brand and lower(model) = :model and active = true",
                NEWEST, Parameters.with("country", countryCode)
                        .and("brand", brand.trim().toLowerCase(Locale.ROOT))
                        .and("model", model.trim().toLowerCase(Locale.ROOT)));
    }

    /** Active lines of a segment. */
    public List<MaintenancePlan> ofSize(String countryCode, String vehicleSize) {
        if (vehicleSize == null) {
            return List.of();
        }
        return list("countryCode = :country and vehicleSize = :size and active = true", NEWEST,
                Parameters.with("country", countryCode).and("size", vehicleSize));
    }

    public PanacheQuery<MaintenancePlan> page(String countryCode, boolean activeOnly, int page, int size) {
        Sort sort = Sort.descending("active").and("brand").and("model").and("vehicleSize").and("serviceKind").and("id");
        if (activeOnly) {
            return find("countryCode = :country and active = true", sort, Parameters.with("country", countryCode))
                    .page(page, size);
        }
        return find("countryCode = :country", sort, Parameters.with("country", countryCode)).page(page, size);
    }
}
