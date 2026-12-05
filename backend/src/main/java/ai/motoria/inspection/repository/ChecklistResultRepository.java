package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.ChecklistResult;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ChecklistResultRepository implements PanacheRepositoryBase<ChecklistResult, UUID> {

    public List<ChecklistResult> listByInspection(UUID inspectionId) {
        return list("inspectionId", inspectionId);
    }
}
