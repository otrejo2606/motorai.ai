package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.InspectionAlert;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class InspectionAlertRepository implements PanacheRepositoryBase<InspectionAlert, UUID> {

    public List<InspectionAlert> listByInspection(UUID inspectionId) {
        return list("inspectionId", Sort.ascending("createdAt"), inspectionId);
    }
}
