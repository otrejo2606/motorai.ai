package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogDtcCode;
import ai.motoria.catalog.domain.CatalogMake;
import ai.motoria.catalog.domain.CatalogObdMakeSetting;
import ai.motoria.catalog.dto.DtcCatalogDtos;
import ai.motoria.catalog.exception.CatalogErrorCodes;
import ai.motoria.catalog.repository.CatalogDtcCodeRepository;
import ai.motoria.catalog.repository.CatalogMakeRepository;
import ai.motoria.catalog.repository.CatalogObdMakeSettingRepository;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.DtcCatalogHit;
import ai.motoria.common.port.DtcCatalogPort;
import ai.motoria.common.port.ObdProtocol;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Catalog of trouble codes by make (add-lectura-obd, design D1 and D5): lookup for the inspection
 * ({@link DtcCatalogPort}) and maintenance by the ADMIN (search, CSV import, punctual edit).
 */
@ApplicationScoped
public class CatalogDtcService implements DtcCatalogPort {

    /** Default first model year with OBD-II (United States 1996; EOBD 2001/2004 is covered by per-make settings). */
    public static final int DEFAULT_OBD2_FROM_YEAR = 1996;

    @Inject
    CatalogDtcCodeRepository dtcRepository;

    @Inject
    CatalogMakeRepository makeRepository;

    @Inject
    CatalogObdMakeSettingRepository settingRepository;

    @ConfigProperty(name = "motoria.inspection.obd.obd2-from-year", defaultValue = "1996")
    int obd2FromYear = DEFAULT_OBD2_FROM_YEAR;

    // ---------- Port ----------

    @Override
    @Transactional
    public ObdProtocol protocolFor(String makeCode, Integer year) {
        if (year == null) {
            return ObdProtocol.OBD_II;
        }
        int cut = makeCode == null ? obd2FromYear
                : settingRepository.findByIdOptional(makeCode).map(CatalogObdMakeSetting::getObd2FromYear).orElse(obd2FromYear);
        return protocolByYear(year, cut);
    }

    static ObdProtocol protocolByYear(int year, int cut) {
        return year < cut ? ObdProtocol.OBD_I : ObdProtocol.OBD_II;
    }

    @Override
    @Transactional
    public Map<String, DtcCatalogHit> resolve(ObdProtocol protocol, java.util.Collection<String> codes, String makeCode,
                                              Integer year) {
        if (codes == null || codes.isEmpty()) {
            return Map.of();
        }
        return pick(dtcRepository.listActiveFor(protocol, Set.copyOf(codes), makeCode), protocol, makeCode, year);
    }

    /**
     * Best entry of each code: the make's covering the year (one with a range of years beats one without), then the
     * generic one, only in OBD-II.
     */
    static Map<String, DtcCatalogHit> pick(List<CatalogDtcCode> entries, ObdProtocol protocol, String makeCode,
                                           Integer year) {
        Comparator<CatalogDtcCode> order = Comparator
                .comparing((CatalogDtcCode entry) -> entry.getMakeCode() == null ? 1 : 0)
                .thenComparing(entry -> entry.hasYears() ? 0 : 1);
        Map<String, DtcCatalogHit> hits = new LinkedHashMap<>();
        entries.stream()
                .filter(CatalogDtcCode::isActive)
                .filter(entry -> entry.getProtocol() == protocol)
                .filter(entry -> entry.getMakeCode() == null ? protocol == ObdProtocol.OBD_II
                        : entry.getMakeCode().equals(makeCode))
                .filter(entry -> entry.coversYear(year))
                .sorted(order)
                .forEach(entry -> hits.putIfAbsent(entry.getCode(), new DtcCatalogHit(entry.getCode(), entry.getProtocol(),
                        entry.getMakeCode(), entry.getSystem(), entry.getDescriptionEs(), entry.getSeverity(),
                        entry.getSource())));
        return hits;
    }

    @Override
    @Transactional
    public Set<String> knownObd1Codes(String makeCode, Integer year) {
        if (makeCode == null) {
            return Set.of();
        }
        return dtcRepository.listActiveObd1(makeCode).stream()
                .filter(entry -> entry.coversYear(year))
                .map(CatalogDtcCode::getCode)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<DtcCatalogDtos.DtcCodeView> search(String text, String make, ObdProtocol protocol, String source,
                                                         Boolean active, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        PanacheQuery<CatalogDtcCode> query = dtcRepository.search(blankToNull(text), upperOrNull(make), protocol,
                blankToNull(source), active, safePage, safeSize);
        List<CatalogDtcCode> entries = query.list();
        Map<String, String> names = makeNames(entries.stream().map(CatalogDtcCode::getMakeCode)
                .filter(code -> code != null).collect(Collectors.toSet()));
        return new PageResponse<>(entries.stream().map(entry -> view(entry, names)).toList(), safePage, safeSize,
                query.count());
    }

    @Transactional
    public List<String> sources() {
        return dtcRepository.sources();
    }

    @Audited
    @Transactional
    public DtcCatalogDtos.DtcCodeView update(UUID id, DtcCatalogDtos.UpdateDtcCode request) {
        CatalogDtcCode entry = dtcRepository.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException(CatalogErrorCodes.CATALOG_DTC_NOT_FOUND, "Trouble code not found"));
        String severity = upperOrNull(request.severity());
        if (severity != null && !CatalogDtcCode.SEVERITIES.contains(severity)) {
            throw new InvalidRequestException(CatalogErrorCodes.CATALOG_DTC_INVALID, "Unknown severity", List.of("severity"));
        }
        entry.edit(request.description().trim(), severity, request.active());
        return view(entry, makeNames(entry.getMakeCode() == null ? Set.of() : Set.of(entry.getMakeCode())));
    }

    /** A row ready to save, or the problems of the row. */
    record Checked(ObdProtocol protocol, String make, Integer yearFrom, Integer yearTo, String code, String system,
                   String description, String severity, String source, List<String> problems) {

        String key() {
            return protocol + "|" + make + "|" + code + "|" + yearFrom + "|" + yearTo;
        }
    }

    /** Problems of one row (codes translated by the backoffice under obdCatalog.import.problems). */
    static Checked check(DtcCatalogDtos.DtcRow row, Set<String> knownMakes) {
        List<String> problems = new ArrayList<>();
        ObdProtocol protocol = row.protocol();
        String make = upperOrNull(row.make());
        String code = normalizeCode(protocol, row.code());
        if (!CatalogDtcCode.validCode(protocol, code)) {
            problems.add(protocol == ObdProtocol.OBD_I ? "obd1Code" : "obd2Code");
        }
        if (make == null && protocol == ObdProtocol.OBD_I) {
            problems.add("makeRequired");
        } else if (make != null && !knownMakes.contains(make)) {
            problems.add("makeUnknown");
        }
        if (row.yearFrom() != null && row.yearTo() != null && row.yearTo() < row.yearFrom()) {
            problems.add("years");
        }
        String system = upperOrNull(row.system());
        if (system != null && !CatalogDtcCode.SYSTEMS.contains(system)) {
            problems.add("system");
        }
        String severity = upperOrNull(row.severity());
        if (severity != null && !CatalogDtcCode.SEVERITIES.contains(severity)) {
            problems.add("severity");
        }
        return new Checked(protocol, make, row.yearFrom(), row.yearTo(), code, system, row.description().trim(), severity,
                row.source().trim(), problems);
    }

    /** OBD-II: upper case without spaces or hyphens; OBD-I: the digits as written. */
    static String normalizeCode(ObdProtocol protocol, String code) {
        if (code == null) {
            return null;
        }
        String trimmed = code.trim();
        return protocol == ObdProtocol.OBD_I ? trimmed : trimmed.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    @Audited
    @Transactional
    public DtcCatalogDtos.ImportResult importAll(DtcCatalogDtos.ImportDtcCodes request) {
        Set<String> makes = request.rows().stream().map(row -> upperOrNull(row.make())).filter(make -> make != null)
                .collect(Collectors.toSet());
        Set<String> knownMakes = makes.isEmpty() ? Set.of()
                : makeRepository.listByCodes(makes).stream().map(CatalogMake::getCode).collect(Collectors.toSet());
        List<Checked> rows = new ArrayList<>();
        List<String> details = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (int index = 0; index < request.rows().size(); index++) {
            Checked checked = check(request.rows().get(index), knownMakes);
            List<String> problems = new ArrayList<>(checked.problems());
            if (problems.isEmpty() && !keys.add(checked.key())) {
                problems.add("duplicate");
            }
            for (String problem : problems) {
                details.add("row " + (index + 1) + ": " + problem);
            }
            rows.add(checked);
        }
        if (!details.isEmpty()) {
            throw new InvalidRequestException(CatalogErrorCodes.CATALOG_DTC_IMPORT_INVALID,
                    "The trouble code import has invalid rows", details);
        }
        Set<UUID> deactivated = new HashSet<>();
        String source = blankToNull(request.replaceSource());
        if (source != null) {
            for (CatalogDtcCode previous : dtcRepository.listActiveBySource(source)) {
                previous.deactivate();
                deactivated.add(previous.getId());
            }
        }
        int created = 0;
        int updated = 0;
        for (Checked row : rows) {
            Optional<CatalogDtcCode> existing = dtcRepository.findByKey(row.protocol(), row.make(), row.code(),
                    row.yearFrom(), row.yearTo());
            if (existing.isPresent()) {
                existing.get().replace(row.system(), row.description(), row.severity(), row.source());
                deactivated.remove(existing.get().getId());
                updated++;
            } else {
                dtcRepository.persist(CatalogDtcCode.create(row.protocol(), row.make(), row.yearFrom(), row.yearTo(),
                        row.code(), row.system(), row.description(), row.severity(), row.source()));
                created++;
            }
        }
        // An entry of the replaced source that the load brings back is updated, not deactivated.
        return new DtcCatalogDtos.ImportResult(created, updated, deactivated.size());
    }

    private Map<String, String> makeNames(Set<String> codes) {
        if (codes.isEmpty()) {
            return Map.of();
        }
        Map<String, String> names = new HashMap<>();
        makeRepository.listByCodes(codes).forEach(make -> names.put(make.getCode(), make.getName()));
        return names;
    }

    private static DtcCatalogDtos.DtcCodeView view(CatalogDtcCode entry, Map<String, String> names) {
        return new DtcCatalogDtos.DtcCodeView(entry.getId(), entry.getProtocol(), entry.getMakeCode(),
                entry.getMakeCode() == null ? null : names.get(entry.getMakeCode()), entry.getYearFrom(), entry.getYearTo(),
                entry.getCode(), entry.getSystem(), entry.getDescriptionEs(), entry.getSeverity(), entry.getSource(),
                entry.isActive(), entry.getUpdatedAt(), entry.getUpdatedBy());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String upperOrNull(String value) {
        String text = blankToNull(value);
        return text == null ? null : text.toUpperCase(Locale.ROOT);
    }
}
