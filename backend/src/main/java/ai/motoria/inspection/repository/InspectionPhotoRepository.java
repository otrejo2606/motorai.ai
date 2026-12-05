package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.InspectionPhoto;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class InspectionPhotoRepository implements PanacheRepositoryBase<InspectionPhoto, UUID> {

    public List<InspectionPhoto> listByInspection(UUID inspectionId) {
        return list("inspectionId", Sort.ascending("slot"), inspectionId);
    }

    public Optional<InspectionPhoto> findByInspectionAndSlot(UUID inspectionId, String slot) {
        return find("inspectionId = ?1 and slot = ?2", inspectionId, slot).firstResultOptional();
    }

    /**
     * Vehicle of an inspection photo that uses the media, if any (photo reuse rule, F2 design D5).
     */
    public Optional<UUID> vehicleOfMedia(UUID mediaId) {
        return find("mediaId", mediaId).firstResultOptional().map(InspectionPhoto::getVehicleId);
    }
}
