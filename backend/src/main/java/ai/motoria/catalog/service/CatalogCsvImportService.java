package ai.motoria.catalog.service;

import ai.motoria.catalog.dto.CatalogRequests;
import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.exception.CatalogErrorCodes;
import ai.motoria.catalog.repository.CatalogModelRepository;
import ai.motoria.catalog.repository.CatalogVersionRepository;
import ai.motoria.common.exception.InvalidRequestException;
import io.quarkus.cache.CacheInvalidateAll;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Import of versions from a CSV text by an ADMIN (add-catalogo-vehiculos, design D7). Every line is checked with
 * {@link CatalogVersionRules}; a bad line is reported with its number, field and reason and the others still load. A
 * version that already exists is skipped, never rewritten. With {@code dryRun} nothing is written. The text is
 * comma separated, UTF-8, with the header {@link #HEADER}; a field may be quoted with double quotes (a double quote
 * inside is written twice).
 */
@ApplicationScoped
public class CatalogCsvImportService {

    @Inject
    CatalogAuditTrail auditTrail;

    public static final List<String> HEADER = List.of("model_code", "name", "year_from", "year_to", "body_type",
            "fuel_type", "displacement_cc", "drive_type", "transmission", "doors");
    public static final int MAX_ROWS = 5000;

    static final String ERROR_FORMAT = "FORMAT";
    static final String ERROR_INVALID = "INVALID";
    static final String ERROR_MODEL = "MODEL_NOT_FOUND";
    static final String ERROR_DUPLICATE = "DUPLICATE_IN_FILE";

    @Inject
    CatalogModelRepository modelRepository;

    @Inject
    CatalogVersionRepository versionRepository;

    @Inject
    CatalogAdminService adminService;

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.VERSIONS_CACHE)
    public CatalogViews.ImportReport importVersions(CatalogRequests.ImportVersions request) {
        auditTrail.record(request.dryRun() ? "IMPORT_VERSIONS_DRY_RUN" : "IMPORT_VERSIONS", "csv");
        List<String> lines = request.csv().lines().toList();
        if (lines.isEmpty() || !HEADER.equals(header(lines.get(0)))) {
            throw new InvalidRequestException(CatalogErrorCodes.CATALOG_CSV_INVALID,
                    "The first line must be the header " + String.join(",", HEADER));
        }
        if (lines.size() - 1 > MAX_ROWS) {
            throw new InvalidRequestException(CatalogErrorCodes.CATALOG_CSV_INVALID,
                    "At most " + MAX_ROWS + " lines per file");
        }
        List<CatalogViews.ImportError> errors = new ArrayList<>();
        Map<String, Boolean> modelExists = new HashMap<>();
        Set<String> seen = new HashSet<>();
        int rows = 0;
        int created = 0;
        int skipped = 0;
        for (int index = 1; index < lines.size(); index++) {
            String line = lines.get(index);
            int lineNumber = index + 1;
            if (line.isBlank()) {
                continue;
            }
            rows++;
            List<String> fields = splitLine(line);
            if (fields == null || fields.size() != HEADER.size()) {
                errors.add(new CatalogViews.ImportError(lineNumber, null, ERROR_FORMAT,
                        "Expected " + HEADER.size() + " comma separated fields"));
                continue;
            }
            List<CatalogViews.ImportError> lineErrors = new ArrayList<>();
            CatalogVersionRules.Draft draft = CatalogVersionRules.normalize(new CatalogVersionRules.Draft(
                    fields.get(0), fields.get(1),
                    integer(fields.get(2), "year_from", lineNumber, lineErrors),
                    integer(fields.get(3), "year_to", lineNumber, lineErrors),
                    fields.get(4), fields.get(5),
                    integer(fields.get(6), "displacement_cc", lineNumber, lineErrors),
                    fields.get(7), fields.get(8),
                    integer(fields.get(9), "doors", lineNumber, lineErrors)));
            for (CatalogVersionRules.Problem problem : CatalogVersionRules.check(draft)) {
                lineErrors.add(new CatalogViews.ImportError(lineNumber, problem.field(), ERROR_INVALID,
                        problem.message()));
            }
            if (lineErrors.isEmpty() && !modelExists.computeIfAbsent(draft.modelCode(),
                    code -> modelRepository.findByIdOptional(code).isPresent())) {
                lineErrors.add(new CatalogViews.ImportError(lineNumber, "model_code", ERROR_MODEL,
                        "Unknown model code " + draft.modelCode()));
            }
            String code = lineErrors.isEmpty() ? CatalogVersionRules.codeOf(draft) : null;
            if (lineErrors.isEmpty() && (code == null || code.length() > 160)) {
                lineErrors.add(new CatalogViews.ImportError(lineNumber, "name", ERROR_INVALID,
                        "The version code would be empty or longer than 160 characters"));
            }
            if (!lineErrors.isEmpty()) {
                errors.addAll(lineErrors);
                continue;
            }
            if (!seen.add(code)) {
                errors.add(new CatalogViews.ImportError(lineNumber, "name", ERROR_DUPLICATE,
                        "Same version as an earlier line: " + code));
                continue;
            }
            if (versionRepository.findByIdOptional(code).isPresent()) {
                skipped++;
                continue;
            }
            if (!request.dryRun()) {
                adminService.newVersion(draft);
            }
            created++;
        }
        return new CatalogViews.ImportReport(request.dryRun(), rows, created, skipped, errors);
    }

    static List<String> header(String line) {
        List<String> fields = splitLine(line);
        if (fields == null) {
            return List.of();
        }
        // A spreadsheet may start the file with the byte order mark (code point FEFF).
        return fields.stream().map(field -> field.replace(String.valueOf((char) 0xFEFF), "").trim()
                .toLowerCase(Locale.ROOT)).toList();
    }

    /**
     * Fields of one CSV line, or null when a quote is not closed.
     */
    static List<String> splitLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        int i = 0;
        while (i < line.length()) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i += 2;
                        continue;
                    }
                    quoted = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
            i++;
        }
        if (quoted) {
            return null;
        }
        fields.add(current.toString());
        return fields;
    }

    static Integer integer(String value, String field, int line, List<CatalogViews.ImportError> errors) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException exception) {
            errors.add(new CatalogViews.ImportError(line, field, ERROR_INVALID, "Not a whole number: " + value.trim()));
            return null;
        }
    }
}
