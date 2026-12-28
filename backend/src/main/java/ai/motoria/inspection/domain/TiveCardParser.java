package ai.motoria.inspection.domain;

import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the text of a TIVE card of DEKRA (add-lectura-tive-dekra, design D2): the text of a PDF (PDFBox) or the text a
 * person or an OCR copied from the card. It is tolerant: labels with or without accents and in any case, the value on
 * the same line as its label or on the next one, kilometers with separators ("62.795 Km"), VIN letters misread by the
 * OCR (O for 0, I for 1), month names in Spanish or English. Fields it cannot read stay null; the analyst completes them.
 * The normalizers are public so the AI reading and the analyst's corrections go through the same rules.
 */
public final class TiveCardParser {

    static final int MAX_TEXT = 200;
    static final int MAX_DEFECTS = 40;
    static final int MAX_MEASUREMENTS = 10;

    private static final Pattern CARD_NUMBER = Pattern.compile("\\b(\\d{3})\\s*-\\s*(\\d{8})\\s*-\\s*(\\d{5,8})\\b");
    private static final Pattern PLATE_VALUE = Pattern.compile("\\b([A-Z]{1,4}[\\s-]?\\d{2,6}|\\d{3,6})\\b");
    private static final Pattern VIN_VALUE = Pattern.compile("^[A-HJ-NPR-Z0-9]{17}$");
    private static final Pattern NUMBER = Pattern.compile("\\d{1,3}(?:[.,\\s]\\d{3})+(?!\\d)|\\d+");
    private static final Pattern DATE_DMY = Pattern.compile("(\\d{1,2})\\s*[/.-]\\s*(\\d{1,2})\\s*[/.-]\\s*(\\d{4})");
    private static final Pattern DATE_ISO = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})");
    private static final Pattern YEAR = Pattern.compile("\\b(19[5-9]\\d|20\\d\\d)\\b");
    private static final Pattern MONTH_YEAR_NUM = Pattern.compile("\\b(\\d{1,2})\\s*[/-]\\s*(\\d{4})\\b");
    private static final Pattern YEAR_MONTH_ISO = Pattern.compile("\\b(\\d{4})-(\\d{2})\\b");
    private static final Pattern RATING = Pattern.compile("\\b(MUY\\s*-?\\s*GRAVE|PELIGROSO|GRAVE|LEVE|LEUE)\\b");
    private static final Pattern DEFECT_CODE = Pattern.compile("^\\s*(\\d{1,2}\\.\\d{1,2})(?!\\d|\\.\\d|/)\\b\\s*(.*)$");
    private static final Pattern DETAIL_CODE = Pattern.compile("\\((\\d{1,2})\\.(\\d{1,2})(?:\\.\\d{1,2})?\\)");
    private static final Pattern RESULT = Pattern.compile(
            "\\b((?:DES)?FAVORABLE(?:\\s+CON\\s+DEFECTOS?(?:\\s+(?:MUY\\s+)?(?:LEVES?|GRAVES?))?)?|RECHAZAD[OA]|PELIGROSO)\\b");
    private static final Pattern SERVICE = Pattern.compile("\\b(ITV\\s+[A-Z]+|RE-?\\s?INSPECCION|PRIMERA\\s+INSPECCION)\\b");
    private static final Pattern STATION = Pattern.compile("\\b(DEKRA\\s?\\d{1,3}\\s*-\\s*[A-Z]+(?:\\s[A-Z]+)?)\\b");

    /** The labels of the card, on the normalized text (upper case, no accents). */
    enum Label {
        PLATE("MATRICULA|PLACA"),
        VIN("(?:CODIGO\\s+)?VIN\\b|NO\\.?\\s*DE\\s+CHASIS"),
        ENGINE("NO\\.?\\s*(?:DE\\s+)?MOTOR"),
        BRAND("\\bMARCA\\b(?!\\s*DE\\s*MOTOR)"),
        ENGINE_BRAND("MARCA\\s+DE\\s+MOTOR"),
        STYLE("\\bESTILO\\b"),
        MODEL("(?<!AN[OI]{1,2}\\s{1,3})\\bMODELO\\b"),
        YEAR("\\bAN(?:O|IO)\\s*(?:DEL\\s+)?MODELO"),
        PREVIOUS_KM("ODOMETRO\\s+ANTERIOR"),
        KM("ODOMETRO\\s+ACTUAL"),
        INSPECTION_DATE("FECHA\\s+DE\\s+INSPECCION(?:\\s+Y\\s+HORA)?"),
        REINSPECTION("FECHA\\s+MAXIMA\\s+(?:DE\\s+)?RE-?\\s?INSPECCION"),
        FIRST_ENTRY("FECHA\\s+(?:DE\\s+)?PRIMER\\s+INGRESO"),
        VALID_UNTIL("\\bVALID[A-Z]*\\s+HASTA"),
        RESULT("RESULTADO(?:\\s+(?:DE\\s+LA\\s+)?REVISION)?"),
        SERVICE("TIPO\\s+DE\\s+SERVICIO"),
        OTHER("BASE\\s+DE\\s+OPERACION|CLASIFICACION\\s+DE\\s+VEHICULO|PMA\\b|PESO\\s+TARA|NO\\.?\\s*DE\\s+PLAZAS|\\bCOLOR\\b"
                + "|TRACCION|NO\\.?\\s*DE\\s+PUERTAS|TIPO\\s+DE\\s+MOTOR|NO\\.?\\s*DE\\s+CILINDROS|COMBUSTIBLE|CILINDRADA"
                + "|POTENCIA|DATOS\\s+INSPECTORES|AUTORIZADO\\s+POR|\\bCIVE\\b|PAG\\s*:");

        final Pattern pattern;

        Label(String regex) {
            this.pattern = Pattern.compile(regex);
        }
    }

    private TiveCardParser() {
    }

    // ---------- Whole text ----------

    public static TiveData parse(String text) {
        if (text == null || text.isBlank()) {
            return new TiveData(null, null, null, null, null, null, null, null, null, null, null, null, List.of(),
                    List.of(), null, null, null);
        }
        List<String> original = text.lines().map(String::strip).toList();
        List<String> lines = original.stream().map(TiveCardParser::normalize).toList();
        String all = String.join("\n", lines);

        Matcher card = CARD_NUMBER.matcher(all);
        String cardNumber = card.find() ? card.group(1) + "-" + card.group(2) + "-" + card.group(3) : null;
        String vin = vin(value(lines, original, Label.VIN));
        if (vin == null) {
            vin = vinAnywhere(all);
        }
        Integer year = year(value(lines, original, Label.YEAR));
        String resultText = result(lines, original);
        String service = service(lines);
        Matcher station = STATION.matcher(all);
        return new TiveData(cardNumber,
                plate(value(lines, original, Label.PLATE)),
                vin,
                text(value(lines, original, Label.BRAND), 40),
                text(value(lines, original, Label.STYLE), 60),
                text(value(lines, original, Label.MODEL), 60),
                year,
                km(value(lines, original, Label.PREVIOUS_KM)),
                km(value(lines, original, Label.KM)),
                date(value(lines, original, Label.INSPECTION_DATE)),
                date(value(lines, original, Label.REINSPECTION)),
                validUntil(value(lines, original, Label.VALID_UNTIL)),
                defects(lines, original),
                measurements(lines, original),
                resultText,
                service,
                station.find() ? station.group(1).replaceAll("\\s+", "") : null);
    }

    /**
     * Fields read by the AI from a photo (keys as in the prompt) through the same normalizers as the text rules.
     */
    public static TiveData fromFields(Map<String, String> fields, List<TiveData.Defect> defects,
                                      List<TiveData.Measurement> measurements) {
        String result = fields.get("result");
        String service = fields.get("serviceType");
        String card = fields.get("cardNumber");
        Matcher cardMatcher = card == null ? null : CARD_NUMBER.matcher(card);
        return new TiveData(
                cardMatcher != null && cardMatcher.find()
                        ? cardMatcher.group(1) + "-" + cardMatcher.group(2) + "-" + cardMatcher.group(3) : null,
                plate(fields.get("plate")),
                vin(fields.get("vin")),
                text(fields.get("brand"), 40),
                text(fields.get("style"), 60),
                text(fields.get("model"), 60),
                year(fields.get("modelYear")),
                km(fields.get("previousOdometerKm")),
                km(fields.get("odometerKm")),
                date(fields.get("inspectionDate")),
                date(fields.get("reinspectionDeadline")),
                validUntil(fields.get("validUntil")),
                cleanDefects(defects),
                cleanMeasurements(measurements),
                text(result, 80),
                text(service, 60),
                text(fields.get("station"), 60));
    }

    /** Same rules over data typed or corrected by the analyst: values are normalized, lists cut to their maximum. */
    public static TiveData clean(TiveData data) {
        return new TiveData(text(data.cardNumber(), 30), plate(data.plate()), vin(data.vin()), text(data.brand(), 40),
                text(data.style(), 60), text(data.model(), 60),
                data.modelYear() != null && data.modelYear() >= 1950 && data.modelYear() <= 2100 ? data.modelYear() : null,
                positive(data.previousOdometerKm()), positive(data.odometerKm()), data.inspectionDate(),
                data.reinspectionDeadline(), data.validUntil(), cleanDefects(data.defects()),
                cleanMeasurements(data.measurements()), text(data.resultText(), 80), text(data.serviceType(), 60),
                text(data.station(), 60));
    }

    private static Integer positive(Integer value) {
        return value == null || value < 0 || value > 3_000_000 ? null : value;
    }

    private static List<TiveData.Defect> cleanDefects(List<TiveData.Defect> defects) {
        List<TiveData.Defect> clean = new ArrayList<>();
        if (defects == null) {
            return clean;
        }
        for (TiveData.Defect defect : defects) {
            if (defect == null || clean.size() >= MAX_DEFECTS) {
                continue;
            }
            String description = text(defect.description(), MAX_TEXT);
            String group = text(defect.group(), 80);
            if (description == null && group == null && defect.code() == null) {
                continue;
            }
            clean.add(new TiveData.Defect(text(defect.code(), 12), group, description, defect.rating()));
        }
        return clean;
    }

    private static List<TiveData.Measurement> cleanMeasurements(List<TiveData.Measurement> measurements) {
        List<TiveData.Measurement> clean = new ArrayList<>();
        if (measurements == null) {
            return clean;
        }
        for (TiveData.Measurement measurement : measurements) {
            if (measurement == null || clean.size() >= MAX_MEASUREMENTS || text(measurement.value(), MAX_TEXT) == null) {
                continue;
            }
            String kind = measurement.kind() == null ? "OTHER" : measurement.kind().toUpperCase(Locale.ROOT);
            if (!List.of("OPACITY", "SUSPENSION", "ALIGNMENT", "BRAKES", "OTHER").contains(kind)) {
                kind = "OTHER";
            }
            clean.add(new TiveData.Measurement(kind, text(measurement.value(), MAX_TEXT)));
        }
        return clean;
    }

    // ---------- Labels ----------

    /** Upper case without accents; the length of the line is kept for the usual Latin characters. */
    static String normalize(String line) {
        String text = Normalizer.normalize(line, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return text.toUpperCase(Locale.ROOT);
    }

    /**
     * Value of a label: what follows it on the same line (up to the next label) or, when nothing does, the next
     * non-empty line that is not a label itself.
     */
    static String value(List<String> lines, List<String> original, Label label) {
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            Matcher matcher = label.pattern.matcher(line);
            if (!matcher.find()) {
                continue;
            }
            String rest = cutAtNextLabel(sameLength(line, original.get(index)).substring(matcher.end()),
                    line.substring(matcher.end()), label);
            if (rest.strip().matches("[:\\s]*[-–—_]{2,}[\\s|]*")) {
                // An empty field printed as dashes ("Fecha máxima de reinspección: ----").
                return null;
            }
            rest = stripLead(rest);
            if (!rest.isEmpty() && rest.chars().anyMatch(Character::isLetterOrDigit)) {
                return rest;
            }
            for (int next = index + 1; next < Math.min(lines.size(), index + 3); next++) {
                String candidate = lines.get(next);
                if (candidate.isBlank()) {
                    continue;
                }
                if (startsWithLabel(candidate)) {
                    break;
                }
                String cut = stripLead(cutAtNextLabel(sameLength(candidate, original.get(next)), candidate, null));
                return cut.isEmpty() ? null : cut;
            }
            return null;
        }
        return null;
    }

    private static String sameLength(String normalized, String original) {
        return normalized.length() == original.length() ? original : normalized;
    }

    private static String cutAtNextLabel(String value, String normalized, Label self) {
        int end = normalized.length();
        for (Label other : Label.values()) {
            if (other == self) {
                continue;
            }
            Matcher matcher = other.pattern.matcher(normalized);
            if (matcher.find() && matcher.start() > 0 && matcher.start() < end) {
                end = matcher.start();
            }
        }
        return value.substring(0, Math.min(end, value.length()));
    }

    private static boolean startsWithLabel(String line) {
        for (Label label : Label.values()) {
            Matcher matcher = label.pattern.matcher(line);
            if (matcher.find() && matcher.start() <= 3) {
                return true;
            }
        }
        return false;
    }

    private static String stripLead(String value) {
        return value.replaceAll("^[\\s:.\\-–_|)(]+", "").replaceAll("[\\s|]+$", "").strip();
    }

    // ---------- Normalizers ----------

    /** Text cut to its maximum with spaces collapsed; null when empty or only dashes. */
    public static String text(String value, int max) {
        if (value == null) {
            return null;
        }
        String text = value.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").strip();
        if (text.isEmpty() || text.matches("[-–_.\\s]+")) {
            return null;
        }
        return text.length() > max ? text.substring(0, max).strip() : text;
    }

    /** Costa Rican plate (ABC123, 123456, CL 123456, MOT 123456) in upper case without spaces or hyphens. */
    public static String plate(String value) {
        if (value == null) {
            return null;
        }
        Matcher matcher = PLATE_VALUE.matcher(normalize(value));
        return matcher.find() ? matcher.group(1).replaceAll("[\\s-]", "") : null;
    }

    /** VIN of 17 characters; O and Q read as 0 and I as 1 (letters a VIN never has). The first one of the value. */
    public static String vin(String value) {
        if (value == null) {
            return null;
        }
        for (String token : normalize(value).split("[\\s/|,;]+")) {
            String candidate = vinCandidate(token.replaceAll("[^A-Z0-9]", ""));
            if (candidate != null) {
                return candidate;
            }
        }
        String joined = vinCandidate(normalize(value).replaceAll("[^A-Z0-9/]", "").split("/")[0]);
        return joined;
    }

    private static String vinCandidate(String token) {
        if (token == null || token.length() != 17) {
            return null;
        }
        String candidate = token.replace('O', '0').replace('Q', '0').replace('I', '1');
        if (!VIN_VALUE.matcher(candidate).matches() || !candidate.matches(".*\\d.*") || !candidate.matches(".*[A-Z].*")) {
            return null;
        }
        return candidate;
    }

    private static String vinAnywhere(String text) {
        Matcher matcher = Pattern.compile("\\b[A-Z0-9]{17}\\b").matcher(text);
        while (matcher.find()) {
            String candidate = vinCandidate(matcher.group());
            if (candidate != null) {
                return candidate;
            }
        }
        return null;
    }

    /** Kilometers: the first number of the value with its thousand separators ("62.795 Km", "62 795"). */
    public static Integer km(String value) {
        if (value == null) {
            return null;
        }
        Matcher matcher = NUMBER.matcher(value);
        if (!matcher.find()) {
            return null;
        }
        String digits = matcher.group().replaceAll("[^0-9]", "");
        if (digits.isEmpty() || digits.length() > 7) {
            return null;
        }
        int km = Integer.parseInt(digits);
        if (normalize(value).matches(".*\\bMI(LLAS|LES)?\\b.*")) {
            km = (int) Math.round(km * 1.609344);
        }
        return km;
    }

    public static Integer year(String value) {
        if (value == null) {
            return null;
        }
        Matcher matcher = YEAR.matcher(value);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : null;
    }

    /** dd/mm/aaaa (also with dots or hyphens) or aaaa-mm-dd; the hour that follows is ignored. */
    public static LocalDate date(String value) {
        if (value == null) {
            return null;
        }
        Matcher iso = DATE_ISO.matcher(value);
        if (iso.find()) {
            return safeDate(Integer.parseInt(iso.group(1)), Integer.parseInt(iso.group(2)), Integer.parseInt(iso.group(3)));
        }
        Matcher dmy = DATE_DMY.matcher(value);
        if (dmy.find()) {
            return safeDate(Integer.parseInt(dmy.group(3)), Integer.parseInt(dmy.group(2)), Integer.parseInt(dmy.group(1)));
        }
        return null;
    }

    private static LocalDate safeDate(int year, int month, int day) {
        try {
            return year < 1950 || year > 2100 ? null : LocalDate.of(year, month, day);
        } catch (DateTimeException exception) {
            return null;
        }
    }

    private static final String[][] MONTHS = {
            {"ENE", "JAN"}, {"FEB"}, {"MAR"}, {"ABR", "APR"}, {"MAY"}, {"JUN"},
            {"JUL"}, {"AGO", "AUG"}, {"SET", "SEP"}, {"OCT"}, {"NOV"}, {"DIC", "DEC"}};

    /** «junio 2028», «JUN-2028», «06/2028» or «2028-06». */
    public static YearMonth validUntil(String value) {
        if (value == null) {
            return null;
        }
        String text = normalize(value);
        Matcher iso = YEAR_MONTH_ISO.matcher(text);
        if (iso.find()) {
            return safeYearMonth(Integer.parseInt(iso.group(1)), Integer.parseInt(iso.group(2)));
        }
        Matcher numeric = MONTH_YEAR_NUM.matcher(text);
        if (numeric.find()) {
            return safeYearMonth(Integer.parseInt(numeric.group(2)), Integer.parseInt(numeric.group(1)));
        }
        Matcher year = YEAR.matcher(text);
        if (!year.find()) {
            return null;
        }
        Matcher word = Pattern.compile("\\b([A-Z]{3,10})\\b").matcher(text);
        while (word.find()) {
            String prefix = word.group(1).substring(0, 3);
            for (int month = 0; month < MONTHS.length; month++) {
                for (String name : MONTHS[month]) {
                    if (name.equals(prefix)) {
                        return safeYearMonth(Integer.parseInt(year.group(1)), month + 1);
                    }
                }
            }
        }
        return null;
    }

    private static YearMonth safeYearMonth(int year, int month) {
        return year < 1950 || year > 2100 || month < 1 || month > 12 ? null : YearMonth.of(year, month);
    }

    // ---------- Result and service ----------

    private static String result(List<String> lines, List<String> original) {
        int from = indexOf(lines, Label.RESULT.pattern);
        for (int index = Math.max(0, from); index < lines.size(); index++) {
            Matcher matcher = RESULT.matcher(lines.get(index));
            if (matcher.find()) {
                String line = sameLength(lines.get(index), original.get(index));
                return text(line.substring(matcher.start(), matcher.end()), 80);
            }
        }
        return null;
    }

    private static String service(List<String> lines) {
        int from = indexOf(lines, Label.SERVICE.pattern);
        for (int index = Math.max(0, from); index < lines.size(); index++) {
            String line = lines.get(index);
            if (Label.REINSPECTION.pattern.matcher(line).find()) {
                continue;
            }
            Matcher matcher = SERVICE.matcher(line);
            if (matcher.find()) {
                String value = matcher.group(1);
                return value.startsWith("ITV") ? "ITV " + capitalize(value.substring(4).strip())
                        : value.startsWith("RE") ? "Reinspección" : "Primera inspección";
            }
        }
        return null;
    }

    private static String capitalize(String word) {
        String lower = word.toLowerCase(Locale.ROOT).replace("periodica", "periódica");
        return lower.isEmpty() ? lower : Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private static int indexOf(List<String> lines, Pattern pattern) {
        for (int index = 0; index < lines.size(); index++) {
            if (pattern.matcher(lines.get(index)).find()) {
                return index;
            }
        }
        return -1;
    }

    // ---------- Defects ----------

    private static boolean isDefectsHeader(String line) {
        return line.contains("INFORME DEL VEHICULO") || line.contains("MANUAL DE PROCEDIMIENTO")
                || (line.contains("CODIGO") && (line.contains("DESCRIPCION") || line.contains("CALIFICACION")))
                || line.strip().equals("DESCRIPCION") || line.strip().equals("CALIFICACION") || line.strip().equals("CODIGO");
    }

    private static boolean endsDefects(String line) {
        return line.contains("MEDICIONES") || line.contains("OBSERVACIONES") || Label.RESULT.pattern.matcher(line).find();
    }

    static List<TiveData.Defect> defects(List<String> lines, List<String> original) {
        int start = -1;
        for (int index = 0; index < lines.size(); index++) {
            if (isDefectsHeader(lines.get(index))) {
                start = index;
            }
            if (start >= 0 && endsDefects(lines.get(index))) {
                break;
            }
        }
        List<TiveData.Defect> defects = new ArrayList<>();
        if (start < 0) {
            return defects;
        }
        String code = null;
        StringBuilder pending = null;
        String loneGroup = null;
        TiveRating loneRating = null;
        for (int index = start + 1; index < lines.size() && defects.size() < MAX_DEFECTS; index++) {
            String line = lines.get(index);
            if (endsDefects(line)) {
                break;
            }
            if (line.isBlank() || isDefectsHeader(line)) {
                continue;
            }
            String text = sameLength(line, original.get(index));
            Matcher codeMatcher = DEFECT_CODE.matcher(line);
            Matcher detail = DETAIL_CODE.matcher(line);
            boolean startsDefect = codeMatcher.find() || (pending == null && detail.find());
            if (startsDefect) {
                if (pending != null) {
                    finish(defects, code, pending.toString(), loneGroup, loneRating);
                    loneGroup = null;
                    loneRating = null;
                }
                if (codeMatcher.find(0)) {
                    code = codeMatcher.group(1);
                    pending = new StringBuilder(text.substring(codeMatcher.start(2)));
                } else {
                    code = detail.group(1) + "." + detail.group(2);
                    pending = new StringBuilder(text);
                }
            } else if (pending != null) {
                pending.append(' ').append(text);
            } else {
                Matcher rating = RATING.matcher(line);
                if (rating.find()) {
                    loneRating = TiveRating.parse(rating.group(1)).orElse(null);
                    String rest = text(text.substring(0, rating.start()) + text.substring(rating.end()), 80);
                    loneGroup = rest == null ? loneGroup : rest;
                } else if (line.matches("[A-Z ,/]{3,40}")) {
                    loneGroup = text(text, 80);
                }
                continue;
            }
            if (RATING.matcher(normalize(pending.toString())).find()) {
                finish(defects, code, pending.toString(), loneGroup, loneRating);
                pending = null;
                code = null;
                loneGroup = null;
                loneRating = null;
            }
        }
        if (pending != null && defects.size() < MAX_DEFECTS) {
            finish(defects, code, pending.toString(), loneGroup, loneRating);
        }
        return defects;
    }

    private static void finish(List<TiveData.Defect> defects, String code, String raw, String loneGroup,
                               TiveRating loneRating) {
        String normalized = normalize(raw);
        TiveRating rating = loneRating;
        String text = raw;
        Matcher matcher = RATING.matcher(normalized);
        int lastStart = -1;
        int lastEnd = -1;
        while (matcher.find()) {
            lastStart = matcher.start();
            lastEnd = matcher.end();
            rating = TiveRating.parse(matcher.group(1)).orElse(rating);
        }
        if (lastStart >= 0 && normalized.length() == raw.length()) {
            text = raw.substring(0, lastStart) + raw.substring(lastEnd);
        } else if (lastStart >= 0) {
            text = normalized.substring(0, lastStart) + normalized.substring(lastEnd);
        }
        text = text.strip();
        String group = loneGroup;
        String description = text;
        int paren = text.indexOf('(');
        if (paren > 0) {
            String before = text(text.substring(0, paren), 80);
            if (before != null && before.matches(".*\\p{L}.*")) {
                group = before;
            }
            description = text.substring(paren);
        } else if (paren < 0 && group == null) {
            description = text;
        }
        description = text(description == null ? null : description.replaceAll("[\\s\\-–]+$", ""), MAX_TEXT);
        if (description == null && group == null) {
            return;
        }
        defects.add(new TiveData.Defect(code, group, description, rating));
    }

    // ---------- Measurements ----------

    static List<TiveData.Measurement> measurements(List<String> lines, List<String> original) {
        int start = indexOf(lines, Pattern.compile("\\bMEDICIONES\\b"));
        List<TiveData.Measurement> measurements = new ArrayList<>();
        if (start < 0) {
            return measurements;
        }
        for (int index = start + 1; index < lines.size() && measurements.size() < MAX_MEASUREMENTS; index++) {
            String line = lines.get(index);
            if (line.contains("OBSERVACIONES") || Label.RESULT.pattern.matcher(line).find()) {
                break;
            }
            if (line.isBlank()) {
                continue;
            }
            String kind = measurementKind(line);
            String value = sameLength(line, original.get(index))
                    .replaceFirst("(?iu)^\\s*(opa|susp|al[ií]n|fren)\\p{L}*\\.?\\s*:?", "");
            String clean = text(value, MAX_TEXT);
            if (clean != null) {
                measurements.add(new TiveData.Measurement(kind, clean));
            }
        }
        return measurements;
    }

    static String measurementKind(String line) {
        String text = line.strip();
        if (text.startsWith("OPA") || text.contains("OPACIDAD")) {
            return "OPACITY";
        }
        if (text.startsWith("SUSP")) {
            return "SUSPENSION";
        }
        if (text.startsWith("ALIN") || text.contains("DESVIO")) {
            return "ALIGNMENT";
        }
        if (text.startsWith("FREN") || text.contains("DESEQUILIBRIO")) {
            return "BRAKES";
        }
        return "OTHER";
    }

    /** First defect of a rating, for messages. */
    public static Optional<TiveData.Defect> first(TiveData data, TiveRating rating) {
        return data.defects().stream().filter(defect -> defect.rating() == rating).findFirst();
    }
}
