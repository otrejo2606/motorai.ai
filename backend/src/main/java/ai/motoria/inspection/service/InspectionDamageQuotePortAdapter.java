package ai.motoria.inspection.service;

import ai.motoria.common.port.InspectionDamageQuotePort;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionPhoto;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.inspection.repository.DamageFindingRepository;
import ai.motoria.inspection.repository.InspectionPhotoRepository;
import ai.motoria.inspection.repository.InspectionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Implementation of {@link InspectionDamageQuotePort} (add-servicios-carro): only the seller of a completed inspection
 * gets its damages and the media of the photo where each one was found; anyone else gets nothing (no hint that the
 * inspection exists).
 */
@ApplicationScoped
public class InspectionDamageQuotePortAdapter implements InspectionDamageQuotePort {

    @Inject
    InspectionRepository inspectionRepository;

    @Inject
    DamageFindingRepository damageFindingRepository;

    @Inject
    InspectionPhotoRepository inspectionPhotoRepository;

    @Override
    @Transactional
    public List<Damage> damagesOfOwner(UUID inspectionId, UUID ownerId) {
        if (inspectionId == null || ownerId == null) {
            return List.of();
        }
        Inspection inspection = inspectionRepository.findByIdOptional(inspectionId).orElse(null);
        if (inspection == null || !ownerId.equals(inspection.getSellerId())
                || inspection.getStatus() != InspectionStatus.COMPLETED) {
            return List.of();
        }
        return damageFindingRepository.listByInspection(inspectionId).stream()
                .filter(DamageFinding::counts)
                .map(finding -> new Damage(finding.getId(), name(finding.getPanel()), name(finding.getDamageType()),
                        name(finding.getSeverity()), finding.getCostMin(), finding.getCostMax(),
                        finding.getPhotoSlot() == null ? List.of()
                                : inspectionPhotoRepository.findByInspectionAndSlot(inspectionId, finding.getPhotoSlot())
                                        .map(InspectionPhoto::getMediaId).stream().toList()))
                .toList();
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
