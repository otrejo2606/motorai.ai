package ai.motoria.inspection.service;

import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.CertificationSnapshot;
import ai.motoria.common.port.CertificationStatusPort;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.PartnerPublicSnapshot;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.inspection.domain.AlertCode;
import ai.motoria.inspection.domain.ChecklistItem;
import ai.motoria.inspection.domain.DamageFinding;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionAlert;
import ai.motoria.inspection.domain.InspectionPhoto;
import ai.motoria.inspection.domain.ObdCriticality;
import ai.motoria.inspection.dto.InspectionReport;
import ai.motoria.inspection.dto.TiveViews;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import ai.motoria.inspection.integration.InspectionPdfRenderer;
import ai.motoria.inspection.repository.ChecklistItemRepository;
import ai.motoria.inspection.repository.ChecklistResultRepository;
import ai.motoria.inspection.repository.DamageFindingRepository;
import ai.motoria.inspection.repository.InspectionAlertRepository;
import ai.motoria.inspection.repository.InspectionPhotoRepository;
import ai.motoria.inspection.repository.ObdCodeRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Buyer report of an inspection, as JSON and PDF (F2 design D8). Public only while its certificate is active; the
 * seller and the backoffice see it at any time. It never carries owner data, the VIN, the plate nor fraud alerts.
 */
@ApplicationScoped
public class InspectionReportService {

    static final String ODOMETER_CONSISTENT = "CONSISTENT";
    static final String ODOMETER_INCONSISTENT = "INCONSISTENT";
    static final String ODOMETER_UNREADABLE = "UNREADABLE";
    private static final Set<AlertCode> ODOMETER_ISSUES = EnumSet.of(AlertCode.ODOMETER_ROLLBACK,
            AlertCode.ODOMETER_BELOW_DECLARED_HISTORY, AlertCode.ODOMETER_DECLARED_MISMATCH);

    @Inject
    InspectionAccess inspectionAccess;

    @Inject
    InspectionPhotoRepository photoRepository;

    @Inject
    DamageFindingRepository findingRepository;

    @Inject
    InspectionAlertRepository alertRepository;

    @Inject
    ChecklistItemRepository checklistItemRepository;

    @Inject
    ChecklistResultRepository checklistResultRepository;

    @Inject
    ObdCodeRepository obdCodeRepository;

    @Inject
    CertificationStatusPort certificationStatusPort;

    @Inject
    PartnerSchedulingPort partnerSchedulingPort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    MediaPort mediaPort;

    @Inject
    InspectionPdfRenderer pdfRenderer;

    @Inject
    ObdSettings obdSettings;

    @Inject
    TiveCardService tiveCardService;

    @Transactional
    public InspectionReport report(UUID inspectionId) {
        Inspection inspection = inspectionAccess.find(inspectionId);
        Optional<CertificationSnapshot> certification = certificationStatusPort.findByInspection(inspectionId);
        boolean active = certification.map(value -> value.isActiveAt(Instant.now())).orElse(false);
        boolean privileged = inspectionAccess.isSeller(inspection) || inspectionAccess.isBackoffice();
        if (!active && !privileged) {
            throw new NotFoundException(InspectionErrorCodes.INSPECTION_REPORT_NOT_AVAILABLE,
                    "The report is not available");
        }
        return build(inspection, certification.orElse(null), active, privileged);
    }

    @Transactional
    public byte[] pdf(UUID inspectionId, String language) {
        InspectionReport report = report(inspectionId);
        // add-lectura-tive-dekra: the confirmed TIVE card of the listing, if any («Fuente: tarjeta TIVE de DEKRA»).
        TiveViews.Printout tive = tiveCardService.printout(inspectionAccess.find(inspectionId).getListingId()).orElse(null);
        return pdfRenderer.render(report, "en".equalsIgnoreCase(language) ? "en" : "es", tive);
    }

    /**
     * @param privileged seller or backoffice: includes the internal notes of the workshop on each checklist item; the
     *                   public report (active certificate) never carries them
     */
    InspectionReport build(Inspection inspection, CertificationSnapshot certification, boolean active,
                           boolean privileged) {
        UUID id = inspection.getId();
        Optional<VehicleSnapshot> vehicle = vehicleRegistryPort.findVehicle(inspection.getVehicleId());
        Optional<PartnerPublicSnapshot> partner = inspection.getPartnerId() == null ? Optional.empty()
                : partnerSchedulingPort.findPartner(inspection.getPartnerId());
        List<InspectionAlert> counting = alertRepository.listByInspection(id).stream()
                .filter(InspectionAlert::counts)
                .toList();
        List<DamageFinding> findings = findingRepository.listByInspection(id).stream()
                .filter(DamageFinding::counts)
                .toList();
        BigDecimal totalMin = findings.stream().map(DamageFinding::getCostMin).filter(value -> value != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalMax = findings.stream().map(DamageFinding::getCostMax).filter(value -> value != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String currency = findings.stream().map(DamageFinding::getCurrency).filter(value -> value != null)
                .findFirst().orElse(null);
        Map<String, ChecklistItem> items = checklistItemRepository.listAll(inspection.getCountryCode()).stream()
                .collect(Collectors.toMap(ChecklistItem::getCode, Function.identity()));

        return new InspectionReport(
                id,
                inspection.getStatus(),
                inspection.getFinalLevel(),
                certification == null ? null : certification.id(),
                certification == null ? null : certification.status(),
                active,
                certification == null ? null : certification.issuedAt(),
                certification == null ? null : certification.validUntil(),
                inspection.getMode(),
                partner.map(value -> new InspectionReport.Partner(value.name(), value.kind(), value.province())).orElse(null),
                inspection.isPartnerSeal(),
                inspection.getAnalyzedAt(),
                inspection.getDecidedAt(),
                inspection.getReviewer() != null,
                new InspectionReport.Model(inspection.getAiProvider(), inspection.getAiModel(), inspection.getAiPromptVersion()),
                new InspectionReport.Vehicle(
                        vehicle.flatMap(value -> value.attribute("BRAND")).orElse(null),
                        vehicle.flatMap(value -> value.attribute("MODEL")).orElse(null),
                        vehicle.flatMap(value -> value.attribute("YEAR")).orElse(null)),
                photoRepository.listByInspection(id).stream()
                        .filter(InspectionPhoto::isAccepted)
                        .map(photo -> new InspectionReport.Photo(photo.getSlot(),
                                mediaPort.findMedia(photo.getMediaId()).map(MediaSnapshot::publicUrl).orElse(null)))
                        .filter(photo -> photo.publicUrl() != null)
                        .toList(),
                findings.stream()
                        .map(finding -> new InspectionReport.Finding(finding.getPanel(), finding.getDamageType(),
                                finding.getSeverity(), finding.getPhotoSlot(), finding.getBoxX(), finding.getBoxY(),
                                finding.getBoxWidth(), finding.getBoxHeight(), finding.getCostMin(), finding.getCostMax(),
                                finding.getSource()))
                        .toList(),
                totalMin,
                totalMax,
                currency,
                inspection.getOdometerKm(),
                odometerStatus(counting),
                inspection.getVinMatch(),
                inspection.getPlateMatch(),
                inspection.getColorMatch(),
                checklistResultRepository.listByInspection(id).stream()
                        .map(result -> {
                            ChecklistItem item = items.get(result.getItemCode());
                            return new InspectionReport.ChecklistLine(result.getItemCode(),
                                    item == null ? null : item.getLabelKey(),
                                    item == null ? null : item.getCategory(),
                                    result.getResult(), privileged ? result.getNotes() : null);
                        })
                        .toList(),
                obdCodeRepository.listByInspection(id).stream()
                        .map(code -> new InspectionReport.Obd(code.getCode(), code.getCatalogDescription(),
                                code.getDescription(), code.getProtocol(), code.getStatus(), code.getSeverity(),
                                code.getSystem(), code.getCatalogSource(), code.getOrigin(),
                                ObdCriticality.critical(code.getStatus(), code.getSeverity(),
                                        obdSettings.sealCriticalMinSeverity())))
                        .toList());
    }

    static String odometerStatus(List<InspectionAlert> counting) {
        if (counting.stream().anyMatch(alert -> alert.getCode() == AlertCode.ODOMETER_UNREADABLE)) {
            return ODOMETER_UNREADABLE;
        }
        if (counting.stream().anyMatch(alert -> ODOMETER_ISSUES.contains(alert.getCode()))) {
            return ODOMETER_INCONSISTENT;
        }
        return ODOMETER_CONSISTENT;
    }
}
