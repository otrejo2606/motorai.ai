package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.ObdCode;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ObdCodeRepository implements PanacheRepositoryBase<ObdCode, UUID> {

    public List<ObdCode> listByInspection(UUID inspectionId) {
        return list("inspectionId", inspectionId);
    }

    public long deleteByInspection(UUID inspectionId) {
        return delete("inspectionId", inspectionId);
    }
}
