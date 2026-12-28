package ai.motoria.inspection.service;

import ai.motoria.common.port.DamageSummary;
import ai.motoria.common.port.InspectionDamagePort;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.repository.DamageFindingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Implementation of {@link InspectionDamagePort} (add-comparador-precio, design D5). Counts the findings that also
 * count in the buyer report ({@link DamageFinding#counts()}: not dismissed by the analyst). The listing only carries the
 * inspection of a valid certificate, so the inspection asked for is already completed. One query for all the ids.
 */
@ApplicationScoped
public class InspectionDamagePortAdapter implements InspectionDamagePort {

    @Inject
    DamageFindingRepository damageFindingRepository;

    @Override
    @Transactional
    public Map<UUID, DamageSummary> summarize(Collection<UUID> inspectionIds) {
        Map<UUID, int[]> counters = new HashMap<>();
        if (inspectionIds == null || inspectionIds.isEmpty()) {
            return Map.of();
        }
        for (UUID inspectionId : inspectionIds) {
            if (inspectionId != null) {
                counters.put(inspectionId, new int[4]);
            }
        }
        for (DamageFinding finding : damageFindingRepository.listByInspections(counters.keySet())) {
            if (!finding.counts() || finding.getSeverity() == null) {
                continue;
            }
            int[] counter = counters.get(finding.getInspectionId());
            if (counter != null) {
                counter[finding.getSeverity().ordinal()]++;
            }
        }
        Map<UUID, DamageSummary> result = new HashMap<>();
        counters.forEach((id, counter) -> result.put(id, new DamageSummary(counter[0], counter[1], counter[2], counter[3])));
        return result;
    }
}
