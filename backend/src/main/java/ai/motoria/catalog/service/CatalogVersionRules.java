package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.VehicleCatalogCodes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Checks of a version before it is created, shared by the ADMIN form and the CSV import (add-catalogo-vehiculos,
 * design D7). Pure: no database. The same limits as the CHECK constraints of catalog.version (V41).
 */
public final class CatalogVersionRules {

    public static final int MIN_YEAR = 1900;
    public static final int MAX_YEAR = 2100;

    private CatalogVersionRules() {
    }

    /**
     * A version as typed, before normalization. Closed lists are normalized to upper case by {@link #normalize}.
     */
    public record Draft(String modelCode, String name, Integer yearFrom, Integer yearTo, String bodyType,
                        String fuelType, Integer displacementCc, String driveType, String transmission,
                        Integer doors) {
    }

    /** One problem: the field and a short reason in English (the UI translates the error code). */
    public record Problem(String field, String message) {
    }

    /** Trimmed values, closed lists in upper case, blanks as null. Unknown list values are kept to be reported. */
    public static Draft normalize(Draft draft) {
        return new Draft(trim(draft.modelCode()), trim(draft.name()), draft.yearFrom(), draft.yearTo(),
                upper(draft.bodyType()), upper(draft.fuelType()), draft.displacementCc(), upper(draft.driveType()),
                upper(draft.transmission()), draft.doors());
    }

    /** Problems of a normalized draft; empty when it can be created. */
    public static List<Problem> check(Draft draft) {
        List<Problem> problems = new ArrayList<>();
        if (draft.modelCode() == null) {
            problems.add(new Problem("model_code", "required"));
        }
        if (draft.name() == null || VehicleCatalogCodes.slug(draft.name()) == null) {
            problems.add(new Problem("name", "required, with letters or digits"));
        } else if (draft.name().length() > 120) {
            problems.add(new Problem("name", "at most 120 characters"));
        }
        if (draft.yearFrom() == null || draft.yearFrom() < MIN_YEAR || draft.yearFrom() > MAX_YEAR) {
            problems.add(new Problem("year_from", "a year between 1900 and 2100"));
        }
        if (draft.yearTo() != null && (draft.yearTo() < MIN_YEAR || draft.yearTo() > MAX_YEAR
                || (draft.yearFrom() != null && draft.yearTo() < draft.yearFrom()))) {
            problems.add(new Problem("year_to", "empty, or a year from year_from to 2100"));
        }
        if (draft.bodyType() != null && draft.bodyType().length() > 30) {
            problems.add(new Problem("body_type", "at most 30 characters"));
        }
        if (draft.fuelType() != null && !VehicleCatalogCodes.FUEL_TYPES.contains(draft.fuelType())) {
            problems.add(new Problem("fuel_type", "one of " + sorted(VehicleCatalogCodes.FUEL_TYPES)));
        }
        if (draft.displacementCc() != null && (draft.displacementCc() < 1 || draft.displacementCc() > 20000)) {
            problems.add(new Problem("displacement_cc", "between 1 and 20000"));
        }
        if (draft.driveType() != null && !VehicleCatalogCodes.DRIVE_TYPES.contains(draft.driveType())) {
            problems.add(new Problem("drive_type", "one of " + sorted(VehicleCatalogCodes.DRIVE_TYPES)));
        }
        if (draft.transmission() != null && !VehicleCatalogCodes.TRANSMISSIONS.contains(draft.transmission())) {
            problems.add(new Problem("transmission", "one of " + sorted(VehicleCatalogCodes.TRANSMISSIONS)));
        }
        if (draft.doors() != null && (draft.doors() < 0 || draft.doors() > 9)) {
            problems.add(new Problem("doors", "between 0 and 9"));
        }
        return problems;
    }

    /** Code of the version (VehicleCatalogCodes.versionCode); null when the draft has no model, name or year. */
    public static String codeOf(Draft draft) {
        if (draft.yearFrom() == null) {
            return null;
        }
        return VehicleCatalogCodes.versionCode(draft.modelCode(), draft.yearFrom(), draft.name());
    }

    private static String sorted(java.util.Set<String> values) {
        return String.join(", ", values.stream().sorted().toList());
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String upper(String value) {
        String trimmed = trim(value);
        return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
    }
}
