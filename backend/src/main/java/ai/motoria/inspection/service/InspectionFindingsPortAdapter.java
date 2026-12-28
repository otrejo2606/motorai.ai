package ai.motoria.inspection.service;

import ai.motoria.common.port.InspectionFindingsPort;
import ai.motoria.inspection.domain.ChecklistItem;
import ai.motoria.inspection.domain.ChecklistOutcome;
import ai.motoria.inspection.domain.ChecklistResult;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.repository.ChecklistItemRepository;
import ai.motoria.inspection.repository.ChecklistResultRepository;
import ai.motoria.inspection.repository.InspectionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Implementation of {@link InspectionFindingsPort} (add-respaldo-aliados, design D4): checklist items in FAIL or
 * ATTENTION of the last completed inspection, with their category.
 */
@ApplicationScoped
public class InspectionFindingsPortAdapter implements InspectionFindingsPort {

    @Inject
    InspectionRepository inspectionRepository;

    @Inject
    ChecklistResultRepository resultRepository;

    @Inject
    ChecklistItemRepository itemRepository;

    @Override
    @Transactional
    public List<MechanicalFinding> forListing(UUID listingId) {
        return inspectionRepository.listCompletedByListing(listingId).stream().findFirst()
                .map(this::findings).orElse(List.of());
    }

    @Override
    @Transactional
    public List<MechanicalFinding> forInspection(UUID inspectionId) {
        return inspectionId == null ? List.of()
                : inspectionRepository.findByIdOptional(inspectionId).map(this::findings).orElse(List.of());
    }

    private List<MechanicalFinding> findings(Inspection inspection) {
        Map<String, ChecklistItem> items = itemRepository.listAll(inspection.getCountryCode()).stream()
                .collect(Collectors.toMap(ChecklistItem::getCode, Function.identity(), (first, second) -> first));
        List<MechanicalFinding> findings = new ArrayList<>();
        for (ChecklistResult result : resultRepository.listByInspection(inspection.getId())) {
            if (result.getResult() != ChecklistOutcome.FAIL && result.getResult() != ChecklistOutcome.ATTENTION) {
                continue;
            }
            ChecklistItem item = items.get(result.getItemCode());
            String category = item == null ? "OTHER" : item.getCategory().name();
            findings.add(new MechanicalFinding(category, result.getItemCode(), result.getResult().name()));
        }
        return findings;
    }
}
