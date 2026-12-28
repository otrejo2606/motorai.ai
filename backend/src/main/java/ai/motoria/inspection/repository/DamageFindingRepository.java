package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.FindingSource;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class DamageFindingRepository implements PanacheRepositoryBase<DamageFinding, UUID> {

    public List<DamageFinding> listByInspection(UUID inspectionId) {
        return list("inspectionId", Sort.ascending("panel"), inspectionId);
    }

    /**
     * Findings of several inspections (add-comparador-precio: damages of the comparables). Empty input, empty result.
     */
    public List<DamageFinding> listByInspections(Collection<UUID> inspectionIds) {
        if (inspectionIds == null || inspectionIds.isEmpty()) {
            return List.of();
        }
        return list("inspectionId in ?1", List.copyOf(inspectionIds));
    }

    /**
     * A reanalysis replaces the findings proposed by the model; the analyst's findings stay.
     */
    public long deleteAiFindings(UUID inspectionId) {
        return delete("inspectionId = ?1 and source = ?2", inspectionId, FindingSource.AI);
    }
}
