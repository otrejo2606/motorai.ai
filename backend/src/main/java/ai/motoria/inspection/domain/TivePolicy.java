package ai.motoria.inspection.domain;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Classification and validations of a TIVE card (add-lectura-tive-dekra, design D3 and D5). The effect of each rating
 * is configurable (LEVE amber, GRAVE requires a new DEKRA inspection, MUY GRAVE also suspends the seal by default).
 * Each validation answers OK, ALERT or ERROR with a message for the seller and the analyst, written with «usted».
 */
public final class TivePolicy {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Locale ES = Locale.forLanguageTag("es-CR");

    private TivePolicy() {
    }

    /**
     * @param effects      effect of each rating; a rating without an entry is an observation
     * @param maxAgeMonths an inspection older than this raises an alert
     * @param kmTolerance  slack in kilometers for the odometer comparisons
     */
    public record Settings(Map<TiveRating, TiveEffect> effects, int maxAgeMonths, int kmTolerance) {

        public static Settings defaults() {
            Map<TiveRating, TiveEffect> effects = new EnumMap<>(TiveRating.class);
            effects.put(TiveRating.LEVE, TiveEffect.OBSERVATION);
            effects.put(TiveRating.GRAVE, TiveEffect.REINSPECTION);
            effects.put(TiveRating.MUY_GRAVE, TiveEffect.SUSPEND_SEAL);
            return new Settings(effects, 12, 1000);
        }

        public TiveEffect effect(TiveRating rating) {
            return rating == null ? TiveEffect.OBSERVATION : effects.getOrDefault(rating, TiveEffect.OBSERVATION);
        }
    }

    /**
     * What Motoria knows of the vehicle, to compare with the card.
     *
     * @param declaredKm   kilometers declared in the listing
     * @param inspectionKm odometer read by Motoria's latest inspection; null when there is none
     */
    public record Expected(String plate, String vin, String brand, String model, Integer modelYear, Integer declaredKm,
                           Integer inspectionKm) {

        public static final Expected NONE = new Expected(null, null, null, null, null, null, null);
    }

    /**
     * @param code    PLATE, VIN, BRAND, MODEL, YEAR, VALIDITY, INSPECTION_AGE, ODOMETER_ORDER, ODOMETER_DECLARED,
     *                ODOMETER_INSPECTION, RESULT_COHERENCE, REINSPECTION_DATE or DEFECT_RATING
     * @param message Spanish text with «usted»; the portals translate by code, level and params
     */
    public record Check(String code, TiveCheckLevel level, String message, List<String> params) {

        static Check of(String code, TiveCheckLevel level, String message, String... params) {
            return new Check(code, level, message, List.of(params));
        }
    }

    public record ClassifiedDefect(String code, String group, String description, TiveRating rating, TiveEffect effect) {
    }

    /**
     * @param requiresReinspection a defect requires a new DEKRA inspection (shown with the deadline of the card)
     * @param suspendsSeal         a defect suspends the seal for mechanical risk (MECHANICAL_RISK)
     * @param valid                «válida hasta» is not past
     * @param rtvCurrent           the RTV of the listing counts as current: valid and favorable
     */
    public record Assessment(TiveOutcome outcome, TiveRating worstRating, boolean requiresReinspection,
                             LocalDate reinspectionDeadline, boolean suspendsSeal, boolean valid, boolean rtvCurrent,
                             List<ClassifiedDefect> defects) {
    }

    public static Assessment assess(TiveData data, Settings settings, LocalDate today) {
        List<ClassifiedDefect> defects = new ArrayList<>();
        TiveEffect worstEffect = null;
        for (TiveData.Defect defect : data.defects()) {
            TiveEffect effect = settings.effect(defect.rating());
            defects.add(new ClassifiedDefect(defect.code(), defect.group(), defect.description(), defect.rating(), effect));
            if (worstEffect == null || effect.rank() > worstEffect.rank()) {
                worstEffect = effect;
            }
        }
        TiveOutcome outcome;
        if (worstEffect == TiveEffect.SUSPEND_SEAL) {
            outcome = TiveOutcome.DANGEROUS;
        } else if (worstEffect == TiveEffect.REINSPECTION || (worstEffect == null && saysUnfavorable(data.resultText()))) {
            outcome = TiveOutcome.UNFAVORABLE;
        } else if (worstEffect == TiveEffect.OBSERVATION) {
            outcome = TiveOutcome.FAVORABLE_MINOR;
        } else {
            outcome = TiveOutcome.FAVORABLE;
        }
        boolean valid = data.validUntil() != null && !data.validUntil().atEndOfMonth().isBefore(today);
        boolean reinspection = outcome == TiveOutcome.UNFAVORABLE || outcome == TiveOutcome.DANGEROUS;
        return new Assessment(outcome, data.worstRating(), reinspection, reinspection ? data.reinspectionDeadline() : null,
                outcome == TiveOutcome.DANGEROUS, valid, valid && outcome.passed(), List.copyOf(defects));
    }

    public static List<Check> validate(TiveData data, Expected expected, Settings settings, LocalDate today) {
        List<Check> checks = new ArrayList<>();
        checks.add(identity("PLATE", "la placa", "la del", data.plate(), expected.plate()));
        checks.add(identity("VIN", "el VIN", "el del", data.vin(), expected.vin()));
        checks.add(brand(data, expected));
        checks.add(model(data, expected));
        checks.add(year(data, expected));
        checks.add(validity(data, today));
        checks.add(age(data, settings, today));
        checks.addAll(odometer(data, expected, settings));
        checks.add(coherence(data));
        Check reinspection = reinspection(data, settings, today);
        if (reinspection != null) {
            checks.add(reinspection);
        }
        if (data.defects().stream().anyMatch(defect -> defect.rating() == null)) {
            checks.add(Check.of("DEFECT_RATING", TiveCheckLevel.ALERT,
                    "Un defecto no tiene calificación legible (LEVE, GRAVE o MUY GRAVE); el analista la completará."));
        }
        return List.copyOf(checks);
    }

    /** Worst level of the checks (OK when there are none). */
    public static TiveCheckLevel worst(List<Check> checks) {
        TiveCheckLevel worst = TiveCheckLevel.OK;
        for (Check check : checks) {
            if (check.level().ordinal() > worst.ordinal()) {
                worst = check.level();
            }
        }
        return worst;
    }

    // ---------- Identity ----------

    private static Check identity(String code, String what, String ofThe, String read, String expected) {
        if (read == null) {
            return Check.of(code, TiveCheckLevel.ALERT, "No pudimos leer " + what + " de la tarjeta; el analista lo revisará.");
        }
        if (expected == null || expected.isBlank()) {
            return Check.of(code, TiveCheckLevel.ALERT, "El anuncio aún no tiene " + what
                    + " verificado para compararlo con la tarjeta.", read);
        }
        if (compact(read).equals(compact(expected))) {
            return Check.of(code, TiveCheckLevel.OK, capitalize(what) + " coincide con " + ofThe + " vehículo del anuncio.", read);
        }
        return Check.of(code, TiveCheckLevel.ERROR, capitalize(what) + " de la tarjeta (" + read
                + ") no coincide con " + ofThe + " vehículo del anuncio (" + expected
                + "). Verifique que subió la tarjeta de este vehículo.", read, expected);
    }

    private static Check brand(TiveData data, Expected expected) {
        if (data.brand() == null || expected.brand() == null) {
            return Check.of("BRAND", TiveCheckLevel.ALERT, "No hay marca para comparar; el analista la revisará.");
        }
        if (similar(data.brand(), expected.brand())) {
            return Check.of("BRAND", TiveCheckLevel.OK, "La marca coincide con la del anuncio.", data.brand());
        }
        return Check.of("BRAND", TiveCheckLevel.ALERT, "La marca de la tarjeta (" + data.brand()
                + ") no coincide con la del anuncio (" + expected.brand() + ").", data.brand(), expected.brand());
    }

    private static Check model(TiveData data, Expected expected) {
        String read = data.style() != null ? data.style() : data.model();
        if (read == null || expected.model() == null) {
            return Check.of("MODEL", TiveCheckLevel.ALERT, "No hay modelo para comparar; el analista lo revisará.");
        }
        if (similar(read, expected.model()) || (data.model() != null && similar(data.model(), expected.model()))) {
            return Check.of("MODEL", TiveCheckLevel.OK, "El modelo coincide con el del anuncio.", read);
        }
        return Check.of("MODEL", TiveCheckLevel.ALERT, "El estilo o modelo de la tarjeta (" + read
                + ") no coincide con el del anuncio (" + expected.model() + ").", read, expected.model());
    }

    private static Check year(TiveData data, Expected expected) {
        if (data.modelYear() == null || expected.modelYear() == null) {
            return Check.of("YEAR", TiveCheckLevel.ALERT, "No hay año modelo para comparar; el analista lo revisará.");
        }
        if (data.modelYear().equals(expected.modelYear())) {
            return Check.of("YEAR", TiveCheckLevel.OK, "El año modelo coincide con el del anuncio.",
                    String.valueOf(data.modelYear()));
        }
        return Check.of("YEAR", TiveCheckLevel.ERROR, "El año modelo de la tarjeta (" + data.modelYear()
                + ") no coincide con el del anuncio (" + expected.modelYear() + ").",
                String.valueOf(data.modelYear()), String.valueOf(expected.modelYear()));
    }

    // ---------- Validity ----------

    private static Check validity(TiveData data, LocalDate today) {
        YearMonth until = data.validUntil();
        if (until == null) {
            return Check.of("VALIDITY", TiveCheckLevel.ALERT,
                    "No pudimos leer hasta cuándo es válida la tarjeta; el analista lo revisará.");
        }
        if (until.atEndOfMonth().isBefore(today)) {
            return Check.of("VALIDITY", TiveCheckLevel.ERROR, "La tarjeta venció en " + monthYear(until)
                    + ". Suba la tarjeta de su revisión técnica más reciente.", until.toString());
        }
        return Check.of("VALIDITY", TiveCheckLevel.OK, "La tarjeta es válida hasta " + monthYear(until) + ".",
                until.toString());
    }

    private static Check age(TiveData data, Settings settings, LocalDate today) {
        LocalDate date = data.inspectionDate();
        if (date == null) {
            return Check.of("INSPECTION_AGE", TiveCheckLevel.ALERT,
                    "No pudimos leer la fecha de inspección; el analista la revisará.");
        }
        if (date.isAfter(today)) {
            return Check.of("INSPECTION_AGE", TiveCheckLevel.ERROR, "La fecha de inspección (" + DATE.format(date)
                    + ") es posterior a hoy. Revise la tarjeta.", date.toString());
        }
        if (date.plusMonths(Math.max(1, settings.maxAgeMonths())).isBefore(today)) {
            return Check.of("INSPECTION_AGE", TiveCheckLevel.ALERT, "La inspección es del " + DATE.format(date)
                    + ", hace más de " + settings.maxAgeMonths() + " meses.", date.toString(),
                    String.valueOf(settings.maxAgeMonths()));
        }
        return Check.of("INSPECTION_AGE", TiveCheckLevel.OK, "Inspección realizada el " + DATE.format(date) + ".",
                date.toString());
    }

    // ---------- Odometer ----------

    private static List<Check> odometer(TiveData data, Expected expected, Settings settings) {
        List<Check> checks = new ArrayList<>();
        Integer current = data.odometerKm();
        Integer previous = data.previousOdometerKm();
        int tolerance = Math.max(0, settings.kmTolerance());
        if (current == null) {
            checks.add(Check.of("ODOMETER_ORDER", TiveCheckLevel.ALERT,
                    "No pudimos leer el odómetro actual de la tarjeta; el analista lo revisará."));
            return checks;
        }
        if (previous != null && current < previous) {
            checks.add(Check.of("ODOMETER_ORDER", TiveCheckLevel.ERROR, "El odómetro actual (" + km(current)
                    + " km) es menor que el anterior (" + km(previous) + " km): posible alteración del odómetro.",
                    String.valueOf(current), String.valueOf(previous)));
        } else {
            checks.add(Check.of("ODOMETER_ORDER", TiveCheckLevel.OK, previous == null
                    ? "Odómetro registrado por DEKRA: " + km(current) + " km."
                    : "El odómetro avanzó de " + km(previous) + " km a " + km(current) + " km.",
                    String.valueOf(current), previous == null ? "" : String.valueOf(previous)));
        }
        if (expected.declaredKm() != null && expected.declaredKm() > 0) {
            if (current > expected.declaredKm() + tolerance) {
                checks.add(Check.of("ODOMETER_DECLARED", TiveCheckLevel.ALERT, "DEKRA registró " + km(current)
                        + " km, más que los " + km(expected.declaredKm()) + " km declarados en el anuncio: posible "
                        + "alteración del odómetro. Revise el kilometraje que declaró.",
                        String.valueOf(current), String.valueOf(expected.declaredKm())));
            } else {
                checks.add(Check.of("ODOMETER_DECLARED", TiveCheckLevel.OK,
                        "El kilometraje declarado es coherente con el de la tarjeta.",
                        String.valueOf(current), String.valueOf(expected.declaredKm())));
            }
        }
        if (expected.inspectionKm() != null && expected.inspectionKm() > 0) {
            if (current > expected.inspectionKm() + tolerance) {
                checks.add(Check.of("ODOMETER_INSPECTION", TiveCheckLevel.ALERT, "DEKRA registró " + km(current)
                        + " km, más que los " + km(expected.inspectionKm()) + " km que leyó la inspección de Motoria: "
                        + "posible alteración del odómetro.", String.valueOf(current),
                        String.valueOf(expected.inspectionKm())));
            } else {
                checks.add(Check.of("ODOMETER_INSPECTION", TiveCheckLevel.OK,
                        "El odómetro de la inspección de Motoria es coherente con el de la tarjeta.",
                        String.valueOf(current), String.valueOf(expected.inspectionKm())));
            }
        }
        return checks;
    }

    // ---------- Result ----------

    private static Check coherence(TiveData data) {
        boolean severe = data.defects().stream()
                .anyMatch(defect -> defect.rating() == TiveRating.GRAVE || defect.rating() == TiveRating.MUY_GRAVE);
        String result = data.resultText();
        if (result == null) {
            return Check.of("RESULT_COHERENCE", TiveCheckLevel.ALERT,
                    "No pudimos leer el resultado de la revisión; el analista lo revisará.");
        }
        boolean unfavorable = saysUnfavorable(result);
        if (severe && !unfavorable) {
            return Check.of("RESULT_COHERENCE", TiveCheckLevel.ERROR, "La tarjeta dice «" + result
                    + "», pero tiene defectos graves o muy graves. Verifique la tarjeta.", result);
        }
        if (unfavorable && data.defects().isEmpty()) {
            return Check.of("RESULT_COHERENCE", TiveCheckLevel.ALERT, "La tarjeta dice «" + result
                    + "», pero no leímos ningún defecto; el analista lo revisará.", result);
        }
        return Check.of("RESULT_COHERENCE", TiveCheckLevel.OK, "El resultado es coherente con los defectos.", result);
    }

    private static Check reinspection(TiveData data, Settings settings, LocalDate today) {
        Assessment assessment = assess(data, settings, today);
        boolean needed = assessment.requiresReinspection() || saysUnfavorable(data.resultText());
        if (!needed) {
            return null;
        }
        LocalDate deadline = data.reinspectionDeadline();
        if (deadline == null) {
            return Check.of("REINSPECTION_DATE", TiveCheckLevel.ALERT,
                    "El resultado es desfavorable y no leímos la fecha máxima de reinspección; el analista la revisará.");
        }
        if (deadline.isBefore(today)) {
            return Check.of("REINSPECTION_DATE", TiveCheckLevel.ALERT, "El plazo para la reinspección venció el "
                    + DATE.format(deadline) + ". Suba la tarjeta de la reinspección si ya la hizo.", deadline.toString());
        }
        return Check.of("REINSPECTION_DATE", TiveCheckLevel.OK, "Requiere nueva inspección DEKRA a más tardar el "
                + DATE.format(deadline) + ".", deadline.toString());
    }

    /** «Desfavorable», «rechazado» or «peligroso» as printed. */
    public static boolean saysUnfavorable(String result) {
        if (result == null) {
            return false;
        }
        String text = normalize(result);
        return text.contains("DESFAVORABLE") || text.contains("RECHAZAD") || text.contains("PELIGROS");
    }

    // ---------- Helpers ----------

    static String monthYear(YearMonth value) {
        return value.getMonth().getDisplayName(TextStyle.FULL, ES) + " " + value.getYear();
    }

    private static String km(int value) {
        return String.format(ES, "%,d", value).replace('\u00A0', ' ');
    }

    private static String compact(String value) {
        return normalize(value).replaceAll("[^A-Z0-9]", "");
    }

    private static boolean similar(String left, String right) {
        String a = compact(left);
        String b = compact(right);
        return !a.isEmpty() && !b.isEmpty() && (a.contains(b) || b.contains(a));
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT);
    }

    private static String capitalize(String value) {
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
