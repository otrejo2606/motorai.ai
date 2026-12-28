package ai.motoria.inspection.service;

import ai.motoria.common.port.TrustSealEvidencePort;
import ai.motoria.inspection.domain.AlertCode;
import ai.motoria.inspection.domain.ChecklistOutcome;
import ai.motoria.inspection.domain.ChecklistResult;
import ai.motoria.inspection.domain.FailEffect;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionAlert;
import ai.motoria.inspection.domain.InspectionLevel;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.domain.ObdCode;
import ai.motoria.inspection.domain.ObdCriticality;
import ai.motoria.inspection.domain.SealFindingPolicy;
import ai.motoria.inspection.repository.ChecklistItemRepository;
import ai.motoria.inspection.repository.ChecklistResultRepository;
import ai.motoria.inspection.repository.DamageFindingRepository;
import ai.motoria.inspection.repository.InspectionAlertRepository;
import ai.motoria.inspection.repository.InspectionRepository;
import ai.motoria.inspection.repository.ObdCodeRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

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

    @Inject
    ChecklistResultRepository checklistResultRepository;

    @Inject
    ChecklistItemRepository checklistItemRepository;

    @Inject
    ObdCodeRepository obdCodeRepository;

    @Inject
    ObdSettings obdSettings;

    @Inject
    TiveSealSignals tiveSealSignals;

    /** Prefix of an OBD code of the partner inspection (add-lectura-obd): MECHANICAL_OBD_P0217 suspends the seal. */
    static final String OBD_PREFIX = "OBD_";

    /** Prefix of a checklist item that failed and caps the level (brakes, steering...): a critical mechanical risk. */
    static final String CHECKLIST_PREFIX = "CHECKLIST_";

    /** A completed inspection as the suspension rules see it. */
    record Done(UUID id, InspectionMode mode, Instant decidedAt) {
    }

    @Override
    @Transactional
    public SuspensionSignals suspensionSignals(UUID listingId) {
        // add-lectura-tive-dekra: a defect of the confirmed TIVE card that suspends the seal (MUY GRAVE by default) is
        // a mechanical risk, with or without a Motoria inspection.
        return withTive(inspectionSignals(listingId), tiveSealSignals.criticalCodes(listingId));
    }

    static SuspensionSignals withTive(SuspensionSignals signals, List<String> tiveCodes) {
        if (tiveCodes == null || tiveCodes.isEmpty()) {
            return signals;
        }
        List<String> mechanical = new ArrayList<>(signals.mechanicalCritical());
        tiveCodes.stream().filter(code -> !mechanical.contains(code)).forEach(mechanical::add);
        return new SuspensionSignals(signals.vinMismatch(), mechanical, signals.otherCritical(), signals.newDamages(),
                signals.latestInspectionAt());
    }

    private SuspensionSignals inspectionSignals(UUID listingId) {
        List<Inspection> completed = inspectionRepository.listCompletedByListing(listingId);
        if (completed.isEmpty()) {
            return SuspensionSignals.NONE;
        }
        List<Done> done = completed.stream()
                .map(inspection -> new Done(inspection.getId(), inspection.getMode(), inspection.getDecidedAt()))
                .toList();
        Set<UUID> relevant = new LinkedHashSet<>();
        for (InspectionMode mode : InspectionMode.values()) {
            done.stream().filter(inspection -> inspection.mode() == mode).limit(2).forEach(inspection -> relevant.add(inspection.id()));
        }
        Map<UUID, List<InspectionAlert>> alerts = new HashMap<>();
        for (UUID id : relevant) {
            alerts.put(id, alertRepository.listByInspection(id));
        }
        Map<UUID, List<DamageFinding>> findings = damageFindingRepository.listByInspections(relevant).stream()
                .collect(Collectors.groupingBy(DamageFinding::getInspectionId));
        Set<String> cappingFailures = new LinkedHashSet<>();
        Set<String> criticalObd = new LinkedHashSet<>();
        done.stream().filter(inspection -> inspection.mode() == InspectionMode.PARTNER).findFirst().ifPresent(partner -> {
            Inspection inspection = completed.stream().filter(value -> value.getId().equals(partner.id())).findFirst()
                    .orElseThrow();
            for (ChecklistResult line : checklistResultRepository.listByInspection(partner.id())) {
                if (line.getResult() == ChecklistOutcome.FAIL && checklistItemRepository
                        .findByCountryAndCode(inspection.getCountryCode(), line.getItemCode())
                        .map(item -> item.getFailEffect() == FailEffect.CAP_LEVEL).orElse(false)) {
                    cappingFailures.add(line.getItemCode());
                }
            }
            obdCodes(partner.id(), true).forEach(code -> criticalObd.add(code));
        });
        return signals(done, alerts, findings, cappingFailures, criticalObd);
    }

    /**
     * Design D7. {@code completed} comes latest decision first. Only the latest inspection of each mode decides the
     * VIN and the critical risks (a newer review replaces the older one); its damages are compared with the previous
     * inspection of the same mode to find the new ones.
     *
     * @param cappingFailures checklist items of the latest partner inspection that failed and cap the level
     */
    static SuspensionSignals signals(List<Done> completed, Map<UUID, List<InspectionAlert>> alerts,
                                     Map<UUID, List<DamageFinding>> findings, Set<String> cappingFailures) {
        return signals(completed, alerts, findings, cappingFailures, Set.of());
    }

    /**
     * @param criticalObd critical active OBD codes of the latest partner inspection (add-lectura-obd, design D6)
     */
    static SuspensionSignals signals(List<Done> completed, Map<UUID, List<InspectionAlert>> alerts,
                                     Map<UUID, List<DamageFinding>> findings, Set<String> cappingFailures,
                                     Set<String> criticalObd) {
        if (completed.isEmpty()) {
            return SuspensionSignals.NONE;
        }
        boolean vinMismatch = false;
        List<String> mechanical = new ArrayList<>();
        List<String> other = new ArrayList<>();
        Set<String> newDamages = new TreeSet<>();
        for (InspectionMode mode : InspectionMode.values()) {
            List<Done> ofMode = completed.stream().filter(inspection -> inspection.mode() == mode).limit(2).toList();
            if (ofMode.isEmpty()) {
                continue;
            }
            Done latest = ofMode.get(0);
            List<InspectionAlert> latestAlerts = alerts.getOrDefault(latest.id(), List.of());
            List<DamageFinding> latestFindings = findings.getOrDefault(latest.id(), List.of());
            vinMismatch |= latestAlerts.stream().anyMatch(alert -> alert.getCode() == AlertCode.VIN_MISMATCH
                    && SealFindingPolicy.counts(alert.getStatus()));
            List<String> critical = new ArrayList<>();
            classify(latestAlerts.stream().filter(alert -> alert.getCode() != AlertCode.VIN_MISMATCH).toList(),
                    latestFindings, critical, new ArrayList<>());
            if (mode == InspectionMode.PARTNER) {
                mechanical.addAll(critical);
                cappingFailures.forEach(code -> mechanical.add(CHECKLIST_PREFIX + code));
                criticalObd.forEach(code -> mechanical.add(OBD_PREFIX + code));
            } else {
                other.addAll(critical);
            }
            if (ofMode.size() > 1) {
                Set<String> before = damageKeys(findings.getOrDefault(ofMode.get(1).id(), List.of()));
                damageKeys(latestFindings).stream().filter(key -> !before.contains(key)).forEach(newDamages::add);
            }
        }
        return new SuspensionSignals(vinMismatch, mechanical.stream().distinct().toList(),
                other.stream().distinct().toList(), List.copyOf(newDamages), completed.get(0).decidedAt());
    }

    private static Set<String> damageKeys(List<DamageFinding> findings) {
        Set<String> keys = new TreeSet<>();
        for (DamageFinding finding : findings) {
            if (finding.counts() && finding.getPanel() != null && finding.getDamageType() != null) {
                keys.add(finding.getPanel().name() + "." + finding.getDamageType().name());
            }
        }
        return keys;
    }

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
        // add-lectura-obd: the active OBD codes of the mechanical review below the critical threshold are observations
        // (amber); the critical ones suspend the seal through suspensionSignals.
        mechanical.ifPresent(inspection -> obdCodes(inspection.getId(), false)
                .forEach(code -> observations.add(OBD_PREFIX + code)));
        return new InspectionSealEvidence(ai.map(Inspection::getDecidedAt).orElse(null),
                mechanical.map(Inspection::getDecidedAt).orElse(null), critical, observations);
    }

    /** Critical (or, with {@code critical} false, observation) active OBD codes of an inspection. */
    private List<String> obdCodes(UUID inspectionId, boolean critical) {
        return obdCodeRepository.listByInspection(inspectionId).stream()
                .filter(code -> critical
                        ? ObdCriticality.critical(code.getStatus(), code.getSeverity(), obdSettings.sealCriticalMinSeverity())
                        : ObdCriticality.observation(code.getStatus(), code.getSeverity(), obdSettings.sealCriticalMinSeverity()))
                .map(ObdCode::getCode)
                .distinct()
                .toList();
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
