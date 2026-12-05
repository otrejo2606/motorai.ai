package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.OdometerReading;
import ai.motoria.inspection.domain.ReadingSource;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Odometer history by country and normalized plate. Queries use fixed fragments with named parameters.
 */
@ApplicationScoped
public class OdometerReadingRepository implements PanacheRepositoryBase<OdometerReading, UUID> {

    private static final List<ReadingSource> MEASURED = List.of(ReadingSource.AI_PHOTO, ReadingSource.ANALYST);

    public Optional<OdometerReading> findByInspectionAndSource(UUID inspectionId, ReadingSource source) {
        return find("inspectionId = ?1 and source = ?2", inspectionId, source).firstResultOptional();
    }

    public List<OdometerReading> listByInspection(UUID inspectionId) {
        return list("inspectionId", inspectionId);
    }

    /**
     * Highest confirmed measured reading of the plate in other inspections.
     */
    public Optional<Integer> maxConfirmed(String countryCode, String plate, UUID excludedInspectionId) {
        return list("countryCode = :country and plate = :plate and inspectionId <> :excluded and confirmed = true"
                        + " and source in :sources",
                Parameters.with("country", countryCode).and("plate", plate).and("excluded", excludedInspectionId)
                        .and("sources", MEASURED))
                .stream()
                .map(OdometerReading::getReadingKm)
                .max(Integer::compareTo);
    }

    /**
     * Highest mileage declared for the plate in other inspections.
     */
    public Optional<Integer> maxDeclared(String countryCode, String plate, UUID excludedInspectionId) {
        return list("countryCode = :country and plate = :plate and inspectionId <> :excluded and source = :source",
                Parameters.with("country", countryCode).and("plate", plate).and("excluded", excludedInspectionId)
                        .and("source", ReadingSource.SELLER_DECLARED))
                .stream()
                .map(OdometerReading::getReadingKm)
                .max(Integer::compareTo);
    }
}
