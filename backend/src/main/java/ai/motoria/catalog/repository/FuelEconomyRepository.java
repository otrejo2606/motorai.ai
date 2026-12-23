package ai.motoria.catalog.repository;

import ai.motoria.catalog.domain.FuelEconomy;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Persistence only, fixed JPQL with named parameters. Served by {@code ix_fuel_economy_lookup} (V123).
 */
@ApplicationScoped
public class FuelEconomyRepository implements PanacheRepositoryBase<FuelEconomy, UUID> {

    /** Every variant of a make and of any of the model keys in a window of years. */
    public List<FuelEconomy> candidates(String makeCode, Collection<String> modelKeys, int yearFrom, int yearTo) {
        if (makeCode == null || modelKeys == null || modelKeys.isEmpty()) {
            return List.of();
        }
        List<String> keys = modelKeys.stream().map(key -> key.toLowerCase(Locale.ROOT)).distinct().toList();
        return list("lower(makeCode) = :make and lower(modelKey) in :models and modelYear between :from and :to",
                Sort.ascending("modelYear").and("id"),
                Parameters.with("make", makeCode.toLowerCase(Locale.ROOT)).and("models", keys)
                        .and("from", yearFrom).and("to", yearTo));
    }
}
