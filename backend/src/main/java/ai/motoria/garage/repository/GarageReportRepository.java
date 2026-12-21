package ai.motoria.garage.repository;

import ai.motoria.garage.domain.GarageReport;
import ai.motoria.garage.domain.GarageReportKind;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence only. Queries use fixed fragments with named parameters. */
@ApplicationScoped
public class GarageReportRepository implements PanacheRepositoryBase<GarageReport, UUID> {

    /** Every row of these cars, removed ones included (the caller filters what it shows). Latest report first. */
    public List<GarageReport> listByCars(Collection<UUID> carIds) {
        if (carIds.isEmpty()) {
            return List.of();
        }
        return list("carId in :cars", Sort.descending("reportDate"), Parameters.with("cars", carIds));
    }

    public Optional<GarageReport> findLinked(UUID carId, GarageReportKind kind, UUID sourceId) {
        return find("carId = :car and kind = :kind and sourceId = :source",
                Parameters.with("car", carId).and("kind", kind).and("source", sourceId)).firstResultOptional();
    }

    public long deleteByCar(UUID carId) {
        return delete("carId = :car", Parameters.with("car", carId));
    }

    public long countVisible(UUID carId) {
        return count("carId = :car and removedAt is null", Parameters.with("car", carId));
    }
}
