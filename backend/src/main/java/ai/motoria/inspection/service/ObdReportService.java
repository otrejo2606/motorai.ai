package ai.motoria.inspection.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.CertificationSnapshot;
import ai.motoria.common.port.CertificationStatusPort;
import ai.motoria.common.port.DtcCatalogHit;
import ai.motoria.common.port.ListingInspectionPort;
import ai.motoria.common.port.ListingInspectionSnapshot;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.common.port.ObdProtocol;
import ai.motoria.common.port.ObdReportReaderPort;
import ai.motoria.common.port.OperatorContext;
import ai.motoria.common.port.PartnerPublicSnapshot;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.inspection.domain.DtcCode;
import ai.motoria.inspection.domain.DtcResolution;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.inspection.domain.MatchResult;
import ai.motoria.inspection.domain.ObdCode;
import ai.motoria.inspection.domain.ObdCodeOrigin;
import ai.motoria.inspection.domain.ObdReading;
import ai.motoria.inspection.domain.ObdReport;
import ai.motoria.inspection.domain.ObdReportParser;
import ai.motoria.inspection.dto.InspectionRequests;
import ai.motoria.inspection.dto.InspectionViews;
import ai.motoria.inspection.dto.ObdPrintout;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import ai.motoria.inspection.integration.ObdPdfRenderer;
import ai.motoria.inspection.integration.ObdReportTextExtractor;
import ai.motoria.inspection.repository.ObdCodeRepository;
import ai.motoria.inspection.repository.ObdReportRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Import of the workshop's scanner report and printed OBD report (add-lectura-obd, design D2 to D7). The reading is
 * scanner-agnostic: one generic pass of Motoria's rules over the text of any file or pasted text; a photo, a scanned
 * PDF or a text where the rules find no code goes to the AI reading, whose answer passes the same format rules. The
 * workshop always confirms the codes in the preview.
 */
@ApplicationScoped
public class ObdReportService {

    static final String EVIDENCE_PREFIX = "generated/inspection-obd/";

    @Inject
    InspectionAccess inspectionAccess;

    @Inject
    InspectionCaptureService captureService;

    @Inject
    ObdCodeRepository obdCodeRepository;

    @Inject
    ObdReportRepository obdReportRepository;

    @Inject
    ListingInspectionPort listingInspectionPort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    PartnerSchedulingPort partnerSchedulingPort;

    @Inject
    CertificationStatusPort certificationStatusPort;

    @Inject
    MediaPort mediaPort;

    @Inject
    ObdReportReaderPort readerPort;

    @Inject
    DtcResolver resolver;

    @Inject
    ObdSettings settings;

    @Inject
    ObdPdfRenderer pdfRenderer;

    // ---------- Workshop ----------

    /** What the report says, resolved against the catalog of the vehicle's make; nothing is saved. */
    @Transactional
    public InspectionViews.ObdPreview preview(UUID inspectionId, InspectionRequests.ObdReportInput input) {
        Inspection inspection = inspectionAccess.find(inspectionId);
        assertCanImport(inspection);
        ObdReportTextExtractor.Extracted extracted = extract(input);
        ObdVehicle vehicle = vehicle(inspection);
        ObdProtocol suggested = resolver.protocolFor(vehicle);
        ObdProtocol protocol = input.protocol() == null ? suggested : input.protocol();
        ObdReading reading = read(inspection.getId(), extracted, protocol, vehicle, true);
        Map<String, DtcCatalogHit> hits = resolver.lookup(reading.codes().stream().map(ObdReading.Code::code).toList(),
                vehicle);
        List<InspectionViews.ObdPreviewCode> codes = new ArrayList<>();
        for (ObdReading.Code code : reading.codes()) {
            DtcResolution resolution = resolver.resolve(code.code(), code.status(), hits.get(code.code()));
            codes.add(new InspectionViews.ObdPreviewCode(code.code(), code.origin(), code.faultByte(), code.status(),
                    code.scannerDescription(), resolution.description(), resolution.severity(), resolution.system(),
                    resolution.source(), resolution.catalogued(), resolution.manufacturerSpecific(), resolution.rule(),
                    resolver.critical(code.status(), resolution.severity())));
        }
        return new InspectionViews.ObdPreview(fileName(input), extracted.contentType(), extracted.content().length,
                protocol, suggested, vehicle.makeCode(), vehicle.modelYear(), codes, codes.isEmpty(), reading.vin(),
                vehicle.expectedVin(), vinMatch(reading.vin(), vehicle.expectedVin()), reading.odometerKm(),
                vehicle.expectedKm(), kmMatch(reading.odometerKm(), vehicle.expectedKm(), settings.kmTolerance()),
                reading.aiUsed(), reading.aiError());
    }

    /**
     * Rules first; the AI reading for images (photo, scanned PDF) and, when {@code aiFallback}, for a text where the
     * rules found no code.
     */
    ObdReading read(UUID inspectionId, ObdReportTextExtractor.Extracted extracted, ObdProtocol protocol,
                    ObdVehicle vehicle, boolean aiFallback) {
        if (!extracted.hasText()) {
            if (!aiFallback) {
                return new ObdReading(List.of(), null, null, true, null, null);
            }
            return ObdReading.withAi(new ObdReading(List.of(), null, null, false, null, null),
                    readerPort.read(new ObdReportReaderPort.Request(inspectionId, protocol, null, extracted.imagesBase64())),
                    protocol);
        }
        Set<String> known = protocol == ObdProtocol.OBD_I ? resolver.knownObd1Codes(vehicle) : Set.of();
        ObdReading rules = ObdReading.ofRules(ObdReportParser.parse(extracted.text(), protocol, known));
        if (!rules.codes().isEmpty() || !aiFallback || !settings.aiFallback()) {
            return rules;
        }
        String text = extracted.text().length() > ObdSettings.MAX_AI_TEXT
                ? extracted.text().substring(0, ObdSettings.MAX_AI_TEXT) : extracted.text();
        return ObdReading.withAi(rules,
                readerPort.read(new ObdReportReaderPort.Request(inspectionId, protocol, text, List.of())), protocol);
    }

    /**
     * Saves the report as evidence and replaces the inspection's codes with the ones the workshop confirmed. An empty
     * list must be confirmed explicitly (clean vehicle).
     */
    @Audited
    @Transactional
    public InspectionViews.CaptureSession confirm(UUID inspectionId, InspectionRequests.ConfirmObdReport request) {
        Inspection inspection = inspectionAccess.findForUpdate(inspectionId);
        assertCanImport(inspection);
        if (request.codes().isEmpty() && !request.noCodes()) {
            throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_OBD_NO_CODES_UNCONFIRMED,
                    "Confirm that the report has no codes");
        }
        ObdReportTextExtractor.Extracted extracted = extract(request.report());
        ObdVehicle vehicle = vehicle(inspection);
        ObdProtocol protocol = request.report().protocol() == null ? resolver.protocolFor(vehicle)
                : request.report().protocol();
        // The VIN and the odometer for the record come from the rules; the AI is not asked again.
        ObdReading reading = read(inspection.getId(), extracted, protocol, vehicle, false);

        Map<String, InspectionRequests.ObdImportLine> lines = new LinkedHashMap<>();
        for (InspectionRequests.ObdImportLine line : request.codes()) {
            String code = DtcCode.normalize(DtcCode.protocolOf(line.code().trim()), line.code()).orElseThrow();
            lines.putIfAbsent(code, line);
        }
        boolean aiUsed = !extracted.hasText()
                || lines.values().stream().anyMatch(line -> line.origin() == ObdCodeOrigin.AI);
        UUID reportId = UUID.randomUUID();
        String key = EVIDENCE_PREFIX + inspection.getId() + "/" + reportId + "." + extracted.extension();
        mediaPort.storeGeneratedFile(key, extracted.content(), extracted.contentType());
        obdReportRepository.persist(ObdReport.record(reportId, inspection.getId(), key, fileName(request.report()),
                extracted.contentType(), extracted.content().length, sha256(extracted.content()), protocol, reading.vin(),
                reading.odometerKm(), aiUsed, null, lines.size(), inspectionAccess.currentUserId()));
        obdCodeRepository.deleteByInspection(inspection.getId());
        Map<String, DtcCatalogHit> hits = resolver.lookup(lines.keySet(), vehicle);
        for (Map.Entry<String, InspectionRequests.ObdImportLine> entry : lines.entrySet()) {
            InspectionRequests.ObdImportLine line = entry.getValue();
            DtcResolution resolution = resolver.resolve(entry.getKey(), line.status(), hits.get(entry.getKey()));
            ObdCodeOrigin origin = line.origin() == null ? ObdCodeOrigin.RULES : line.origin();
            obdCodeRepository.persist(ObdCode.record(inspection.getId(), resolution.protocol(), entry.getKey(),
                    InspectionCaptureService.clean(line.scannerDescription()), line.status(),
                    line.faultByte() == null ? null : line.faultByte().toUpperCase(Locale.ROOT), origin, reportId,
                    resolution));
        }
        obdCodeRepository.flush();
        return captureService.session(inspectionId);
    }

    private void assertCanImport(Inspection inspection) {
        OperatorContext context = inspectionAccess.assertOperator(inspection);
        if (inspection.getStatus() != InspectionStatus.CAPTURING) {
            throw new InvalidStateException(InspectionErrorCodes.INSPECTION_INVALID_STATE,
                    "The capture has not started or is already closed");
        }
        if (!context.mechanicalCheckOffered()) {
            throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_CHECKLIST_NOT_OFFERED,
                    "The partner does not offer the mechanical check");
        }
    }

    private ObdReportTextExtractor.Extracted extract(InspectionRequests.ObdReportInput input) {
        return ObdReportTextExtractor.extract(input.fileName(), input.contentBase64(), input.text(),
                settings.maxFileBytes(), settings.maxPdfPages());
    }

    /** Name of the uploaded file, for display only (never part of the storage key). */
    static String fileName(InspectionRequests.ObdReportInput input) {
        if (input.contentBase64() == null || input.contentBase64().isBlank() || input.fileName() == null) {
            return null;
        }
        String name = input.fileName().replaceAll("[\\p{Cntrl}/\\\\]", "_").trim();
        return name.isEmpty() ? null : name;
    }

    // ---------- Backoffice: original file ----------

    @Transactional
    public InspectionViews.ObdReportFile reportFile(UUID inspectionId) {
        inspectionAccess.find(inspectionId);
        ObdReport report = obdReportRepository.findLatest(inspectionId)
                .orElseThrow(() -> new NotFoundException(InspectionErrorCodes.INSPECTION_OBD_REPORT_NOT_FOUND,
                        "The inspection has no scanner report"));
        MediaReadUrl url = mediaPort.generatedFileReadUrl(report.getStorageKey());
        return new InspectionViews.ObdReportFile(url.url(), url.expiresAt(), report.getFileName(), report.getContentType());
    }

    public Optional<InspectionViews.ObdReportSummary> summary(UUID inspectionId) {
        return obdReportRepository.findLatest(inspectionId).map(report -> new InspectionViews.ObdReportSummary(
                report.getId(), report.getFileName(), report.getContentType(), report.getSizeBytes(), report.getProtocol(),
                report.getDetectedVin(), report.getDetectedKm(), report.getCodeCount(), report.isNoCodes(),
                report.isAiUsed(), report.getCreatedAt()));
    }

    // ---------- Printed report ----------

    /** Same access as the inspection report: public with an active certificate; seller and backoffice always. */
    @Transactional
    public byte[] pdf(UUID inspectionId, String language) {
        Inspection inspection = inspectionAccess.find(inspectionId);
        Optional<CertificationSnapshot> certification = certificationStatusPort.findByInspection(inspectionId);
        boolean active = certification.map(value -> value.isActiveAt(Instant.now())).orElse(false);
        boolean full = inspectionAccess.isSeller(inspection) || inspectionAccess.isBackoffice();
        if (!active && !full) {
            throw new NotFoundException(InspectionErrorCodes.INSPECTION_REPORT_NOT_AVAILABLE, "The report is not available");
        }
        return pdfRenderer.render(printout(inspection, full), "en".equalsIgnoreCase(language) ? "en" : "es");
    }

    ObdPrintout printout(Inspection inspection, boolean full) {
        ObdVehicle vehicle = vehicle(inspection);
        Optional<ObdReport> report = obdReportRepository.findLatest(inspection.getId());
        String partnerName = inspection.getPartnerId() == null ? null
                : partnerSchedulingPort.findPartner(inspection.getPartnerId()).map(PartnerPublicSnapshot::name).orElse(null);
        List<ObdPrintout.Line> lines = new ArrayList<>();
        Set<String> sources = new LinkedHashSet<>();
        for (ObdCode code : obdCodeRepository.listByInspection(inspection.getId())) {
            lines.add(new ObdPrintout.Line(code.getCode(), code.getFaultByte(), code.getStatus(), code.getSystem(),
                    code.getCatalogDescription(), code.getDescription(), code.getSeverity(), code.getOrigin(),
                    resolver.critical(code.getStatus(), code.getSeverity())));
            if (code.getCatalogSource() != null) {
                sources.add(code.getCatalogSource());
            }
        }
        lines.sort((left, right) -> {
            int bySeverity = Integer.compare(rank(left), rank(right));
            return bySeverity != 0 ? bySeverity : left.code().compareTo(right.code());
        });
        Integer km = report.map(ObdReport::getDetectedKm).orElse(null);
        if (km == null) {
            km = inspection.getOdometerKm();
        }
        ObdProtocol protocol = report.map(ObdReport::getProtocol).orElse(
                lines.stream().anyMatch(line -> DtcCode.protocolOf(line.code()) == ObdProtocol.OBD_I)
                        ? ObdProtocol.OBD_I : ObdProtocol.OBD_II);
        Instant readAt = report.map(ObdReport::getCreatedAt).orElse(inspection.getSubmittedAt() != null
                ? inspection.getSubmittedAt() : inspection.getCaptureStartedAt());
        return new ObdPrintout(inspection.getId(), full, vehicle.brand(), vehicle.model(),
                vehicle.modelYear() == null ? null : String.valueOf(vehicle.modelYear()),
                full ? inspection.getPlate() : null, full ? vehicle.expectedVin() : null, partnerName, readAt, km,
                protocol, lines, full ? inspection.getDecisionNotes() : null, List.copyOf(sources),
                report.map(ObdReport::isAiUsed).orElse(false));
    }

    private static int rank(ObdPrintout.Line line) {
        int severity = line.severity() == null ? 9 : line.severity().ordinal();
        return (line.status().countsAsActive() ? 0 : 10) + severity;
    }

    // ---------- Vehicle ----------

    ObdVehicle vehicle(Inspection inspection) {
        Optional<VehicleSnapshot> registry = vehicleRegistryPort.findVehicle(inspection.getVehicleId());
        Optional<ListingInspectionSnapshot> listing = listingInspectionPort.findForInspection(inspection.getListingId());
        String brand = listing.map(ListingInspectionSnapshot::brand)
                .or(() -> registry.flatMap(value -> value.attribute("BRAND"))).orElse(null);
        String model = registry.flatMap(value -> value.attribute("MODEL")).orElse(null);
        Integer year = listing.map(ListingInspectionSnapshot::modelYear)
                .or(() -> registry.flatMap(value -> value.attribute("YEAR")).flatMap(ObdReportService::parseYear))
                .orElse(null);
        String makeCode = listing.map(ListingInspectionSnapshot::catalogMakeCode).orElse(null);
        if (makeCode == null) {
            makeCode = makeCodeOf(brand);
        }
        String vin = registry.flatMap(value -> value.attribute("VIN")).orElse(inspection.getVinObserved());
        Integer km = inspection.getOdometerKm() != null ? inspection.getOdometerKm()
                : listing.map(ListingInspectionSnapshot::mileage).orElse(inspection.getDeclaredMileage());
        return new ObdVehicle(brand, model, year, makeCode, inspection.getPlate(), vin, km);
    }

    private static Optional<Integer> parseYear(String value) {
        try {
            return Optional.of(Integer.parseInt(value.trim()));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    /** Make text as a catalog code (upper case, no accents, hyphens): the same shape as the catalog's codes. */
    static String makeCodeOf(String brand) {
        if (brand == null) {
            return null;
        }
        String code = Normalizer.normalize(brand, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "-").replaceAll("^-|-$", "");
        return code.isEmpty() ? null : code;
    }

    static MatchResult vinMatch(String detected, String expected) {
        if (detected == null || expected == null || expected.isBlank()) {
            return null;
        }
        return detected.equalsIgnoreCase(expected.replaceAll("[\\s-]", "")) ? MatchResult.MATCH : MatchResult.MISMATCH;
    }

    static MatchResult kmMatch(Integer detected, Integer expected, int tolerance) {
        if (detected == null || expected == null) {
            return null;
        }
        return Math.abs(detected - expected) <= tolerance ? MatchResult.MATCH : MatchResult.MISMATCH;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
