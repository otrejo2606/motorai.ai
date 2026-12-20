package ai.motoria.inspection.service;

import ai.motoria.common.port.TrustSealEvidencePort;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionAlert;
import ai.motoria.inspection.domain.InspectionLevel;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.domain.SealFindingPolicy;
import ai.motoria.inspection.repository.DamageFindingRepository;
import ai.motoria.inspection.repository.InspectionAlertRepository;
import ai.motoria.inspection.repository.InspectionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Implementation of {@link TrustSealEvidencePort} (add-sello-trust-verified, design D3 and D4). The AI review is the
 * last completed inspection with a certified level (both modes run the AI analysis); the mechanical review is the last
 * completed partner inspection with at least PARTNER_INSPECTED. Alerts and damages of those two inspections decide
 * what is critical and what is a minor observation.
 */
@ApplicationScoped
public class InspectionTrustSealPortAdapter implements TrustSealEvidencePort {

    @Inject
    InspectionRepository inspectionRepository;

    @Inject
    InspectionAlertRepository alertRepository;

    @Inject
    DamageFindingRepository damageFindingRepository;

    @Override
    @Transactional
    public InspectionSealEvidence forListing(UUID listingId) {
        List<Inspection> completed = inspectionRepository.listCompletedByListing(listingId);
        Optional<Inspection> ai = completed.stream()
                .filter(inspection -> inspection.getFinalLevel() != null
                        && inspection.getFinalLevel().isAbove(InspectionLevel.NOT_CERTIFIED))
                .findFirst();
        Optional<Inspection> mechanical = completed.stream()
                .filter(inspection -> inspection.getMode() == InspectionMode.PARTNER && inspection.getFinalLevel() != null
                        && inspection.getFinalLevel().rank() >= InspectionLevel.PARTNER_INSPECTED.rank())
                .findFirst();
        if (ai.isEmpty() && mechanical.isEmpty()) {
            return InspectionSealEvidence.NONE;
        }
        Set<UUID> considered = new LinkedHashSet<>();
        ai.ifPresent(inspection -> considered.add(inspection.getId()));
        mechanical.ifPresent(inspection -> considered.add(inspection.getId()));
        List<InspectionAlert> alerts = new ArrayList<>();
        for (UUID id : considered) {
            alerts.addAll(alertRepository.listByInspection(id));
        }
        List<String> critical = new ArrayList<>();
        List<String> observations = new ArrayList<>();
        classify(alerts, damageFindingRepository.listByInspections(considered), critical, observations);
        return new InspectionSealEvidence(ai.map(Inspection::getDecidedAt).orElse(null),
                mechanical.map(Inspection::getDecidedAt).orElse(null), critical, observations);
    }

    static void classify(List<InspectionAlert> alerts, List<DamageFinding> findings, List<String> critical,
                         List<String> observations) {
        for (InspectionAlert alert : alerts) {
            if (!SealFindingPolicy.counts(alert.getStatus())) {
                continue;
            }
            String code = SealFindingPolicy.code(alert.getCode());
            if (SealFindingPolicy.isCritical(alert.getCode(), alert.getSeverity())) {
                critical.add(code);
            } else {
                observations.add(code);
            }
        }
        for (DamageFinding finding : findings) {
            if (!finding.counts() || finding.getSeverity() == null) {
                continue;
            }
            String code = SealFindingPolicy.code(finding.getSeverity());
            if (SealFindingPolicy.isCritical(finding.getSeverity())) {
                critical.add(code);
            } else {
                observations.add(code);
            }
        }
    }
}
