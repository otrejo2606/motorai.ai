package ai.motoria.inspection.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Odometer rules (base requirement "Verificacion del kilometraje", F2 design D6). Readings in miles are converted to
 * kilometers. Only confirmed readings of the same plate feed the rollback rule; declared mileages of earlier listings
 * feed a medium alert. The RTV comparison is deferred until that source exists.
 */
public final class OdometerPolicy {

    static final double KM_PER_MILE = 1.609344;

    private OdometerPolicy() {
    }

    /**
     * @param minConfidence       below it an AI reading is unreadable
     * @param toleranceKm         slack for reading differences
     * @param declaredTolerancePct allowed difference with the declared mileage, as a fraction (0.10 = 10 %)
     */
    public record Settings(
            double minConfidence,
            int toleranceKm,
            double declaredTolerancePct) {
    }

    /**
     * @param readingKm           value read (kilometers), null when not read
     * @param confidence          model confidence; null for a value typed by the analyst (trusted)
     * @param declaredMileage     mileage declared in this listing
     * @param priorConfirmedMaxKm highest confirmed reading of the same plate in other inspections
     * @param priorDeclaredMaxKm  highest mileage declared for the same plate in other inspections
     */
    public record Input(
            Integer readingKm,
            Double confidence,
            Integer declaredMileage,
            Integer priorConfirmedMaxKm,
            Integer priorDeclaredMaxKm) {
    }

    public record Result(
            boolean usable,
            List<AlertDraft> alerts) {
    }

    public static Result evaluate(Input input, Settings settings) {
        List<AlertDraft> alerts = new ArrayList<>();
        Integer km = input.readingKm();
        boolean usable = km != null && km >= 0
                && (input.confidence() == null || input.confidence() >= settings.minConfidence());
        if (!usable) {
            alerts.add(AlertDraft.of(AlertCode.ODOMETER_UNREADABLE));
            return new Result(false, alerts);
        }
        int tolerance = Math.max(0, settings.toleranceKm());
        if (input.priorConfirmedMaxKm() != null && km < input.priorConfirmedMaxKm() - tolerance) {
            alerts.add(AlertDraft.of(AlertCode.ODOMETER_ROLLBACK));
        }
        if (input.priorDeclaredMaxKm() != null && km < input.priorDeclaredMaxKm() - tolerance) {
            alerts.add(AlertDraft.of(AlertCode.ODOMETER_BELOW_DECLARED_HISTORY));
        }
        Integer declared = input.declaredMileage();
        if (declared != null && declared > 0) {
            double allowed = Math.max(tolerance, settings.declaredTolerancePct() * declared);
            if (Math.abs(km - declared) > allowed) {
                alerts.add(AlertDraft.of(AlertCode.ODOMETER_DECLARED_MISMATCH));
            }
        }
        return new Result(true, alerts);
    }

    /**
     * @param digits only digits, as validated by the ai module
     * @param unit   KM or MI
     */
    public static Integer toKilometers(String digits, String unit) {
        if (digits == null || digits.isEmpty()) {
            return null;
        }
        long value;
        try {
            value = Long.parseLong(digits);
        } catch (NumberFormatException exception) {
            return null;
        }
        if ("MI".equals(unit == null ? null : unit.toUpperCase(Locale.ROOT))) {
            value = Math.round(value * KM_PER_MILE);
        }
        return value > Integer.MAX_VALUE ? null : (int) value;
    }
}
