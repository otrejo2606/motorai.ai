package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.ObdReport;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ObdReportRepository implements PanacheRepositoryBase<ObdReport, UUID> {

    /** Latest scanner report imported into the inspection. */
    public Optional<ObdReport> findLatest(UUID inspectionId) {
        return find("inspectionId", Sort.descending("createdAt"), inspectionId).firstResultOptional();
    }
}
