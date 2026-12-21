package ai.motoria.inspection.service;

import ai.motoria.common.port.InspectionHistoryPort;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.repository.InspectionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/** Implementation of {@link InspectionHistoryPort} (add-mi-garaje): completed inspections of a seller for a plate. */
@ApplicationScoped
public class InspectionHistoryPortAdapter implements InspectionHistoryPort {

    @Inject
    InspectionRepository repository;

    @Override
    @Transactional
    public List<CompletedInspection> completedOfSeller(UUID sellerId, String plateKey) {
        if (sellerId == null || plateKey == null || plateKey.isBlank()) {
            return List.of();
        }
        return repository.listCompletedBySellerAndPlate(sellerId, plateKey).stream()
                .map(InspectionHistoryPortAdapter::view).toList();
    }

    private static CompletedInspection view(Inspection inspection) {
        return new CompletedInspection(inspection.getId(), inspection.getListingId(),
                inspection.getFinalLevel() == null ? null : inspection.getFinalLevel().name(),
                inspection.getDecidedAt() != null ? inspection.getDecidedAt() : inspection.getUpdatedAt());
    }
}
