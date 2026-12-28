package ai.motoria.ai.repository;

import ai.motoria.ai.domain.RunningCost;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence only, fixed JPQL with named parameters. The lookup of the comparator is served by
 * {@code ix_running_cost_lookup} (V40), partial on {@code active}.
 */
@ApplicationScoped
public class RunningCostRepository implements PanacheRepositoryBase<RunningCost, UUID> {

    /**
     * The most recently loaded active row that covers the year, if any.
     */
    public Optional<RunningCost> findFor(String countryCode, String brand, String model, int modelYear) {
        if (brand == null || model == null) {
            return Optional.empty();
        }
        return find("countryCode = :country and lower(brand) = :brand and lower(model) = :model and active = true"
                        + " and yearFrom <= :year and yearTo >= :year",
                Sort.descending("createdAt").and("id"),
                Parameters.with("country", countryCode)
                        .and("brand", brand.trim().toLowerCase(Locale.ROOT))
                        .and("model", model.trim().toLowerCase(Locale.ROOT))
                        .and("year", modelYear))
                .firstResultOptional();
    }

    public PanacheQuery<RunningCost> page(String countryCode, boolean activeOnly, int page, int size) {
        Sort sort = Sort.descending("active").and("brand").and("model").and("yearFrom", Sort.Direction.Descending)
                .and("id");
        if (activeOnly) {
            return find("countryCode = :country and active = true", sort, Parameters.with("country", countryCode))
                    .page(page, size);
        }
        return find("countryCode = :country", sort, Parameters.with("country", countryCode)).page(page, size);
    }
}
