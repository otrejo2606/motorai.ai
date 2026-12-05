package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.FindingSource;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class DamageFindingRepository implements PanacheRepositoryBase<DamageFinding, UUID> {

    public List<DamageFinding> listByInspection(UUID inspectionId) {
        return list("inspectionId", Sort.ascending("panel"), inspectionId);
    }

    /**
     * A reanalysis replaces the findings proposed by the model; the analyst's findings stay.
     */
    public long deleteAiFindings(UUID inspectionId) {
        return delete("inspectionId = ?1 and source = ?2", inspectionId, FindingSource.AI);
    }
}
