package ai.motoria.parts.domain;

import java.util.Locale;

/**
 * A vehicle a product fits (add-marketplace-accesorios): make and optional model codes of the vehicle catalog (logical
 * key, checked through the catalog port) and an optional range of model years.
 *
 * @param make  make code of the catalog, e.g. MITSUBISHI
 * @param model model code of the catalog, e.g. MITSUBISHI.OUTLANDER; null fits every model of the make
 */
public record VehicleFit(String make, String model, Integer from, Integer to) {

    public static final int MIN_YEAR = 1950;
    public static final int MAX_YEAR = 2100;

    public VehicleFit {
        if (make == null || make.isBlank()) {
            throw new IllegalArgumentException("compat");
        }
        make = make.strip().toUpperCase(Locale.ROOT);
        model = model == null || model.isBlank() ? null : model.strip().toUpperCase(Locale.ROOT);
        if (model != null && !model.startsWith(make + ".")) {
            throw new IllegalArgumentException("compat");
        }
        if (from != null && (from < MIN_YEAR || from > MAX_YEAR) || to != null && (to < MIN_YEAR || to > MAX_YEAR)
                || from != null && to != null && from > to) {
            throw new IllegalArgumentException("compat");
        }
    }

    /** Whether a car of this make, model and year is covered (a car without year matches any range). */
    public boolean fits(String makeCode, String modelCode, Integer year) {
        if (makeCode == null || !make.equalsIgnoreCase(makeCode)) {
            return false;
        }
        if (model != null && (modelCode == null || !model.equalsIgnoreCase(modelCode))) {
            return false;
        }
        if (year == null) {
            return true;
        }
        return (from == null || year >= from) && (to == null || year <= to);
    }
}
