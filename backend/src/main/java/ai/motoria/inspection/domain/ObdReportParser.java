package ai.motoria.inspection.domain;

import ai.motoria.common.port.ObdProtocol;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Scanner-agnostic reading of an OBD report (add-lectura-obd, design D2). One generic pass over the text, whatever the
 * scanner, app or layout (CSV with columns, handheld scanner printout, pasted text, text of a PDF): no parser per
 * brand and no dependency on column names.
 *
 * <ul>
 * <li>Codes: a letter P, B, C or U, a digit 0-3 and three hex digits, as a whole word. Lower case, a hyphen after the
 * letter ("P-0301") and a space or hyphen after the first digit ("P0 301") are tolerated. A UDS/J2012 failure byte
 * after the code ("P0301-00", "P0301:00", "U0100 87", "B1A00-4B") is kept apart. Codes inside longer tokens (part
 * numbers, VINs, hexadecimal values, dates) are ignored.</li>
 * <li>State: the status word closest to the code on its line; otherwise the "Status: ..." line right after it;
 * otherwise the section header above it; otherwise UNKNOWN. A code repeated in several sections keeps the most serious
 * known state (active &gt; permanent &gt; pending &gt; history).</li>
 * <li>OBD-I (only when the vehicle is OBD-I): the make's own numbers of two to four digits, taken only when they come
 * right after "code", "código", "DTC" or "falla" (kept even without a catalog entry, for the workshop to confirm) or
 * when a number the catalog knows for the make opens the line or a cell. Any other number (volts, km, dates) is
 * ignored.</li>
 * <li>VIN: 17 characters without I, O or Q, preferring the one on a line that says VIN. Odometer: the number after
 * odometer/odómetro/kilometraje/mileage; miles are converted to kilometers.</li>
 * </ul>
 */
public final class ObdReportParser {

    /** Most codes kept from one report: the rest is ignored (a real report has a handful). */
    public static final int MAX_CODES = 60;
    static final int MAX_DESCRIPTION = 300;
    static final int MAX_KM = 2_000_000;

    private static final Pattern CODE = Pattern.compile(
            "(?<![A-Za-z0-9_./\\\\#-])([PBCUpbcu])-?([0-3])[ -]?([0-9A-Fa-f]{3})(?:[-:]([0-9A-Fa-f]{2})| ([0-9A-F]{2}))?"
                    + "(?![A-Za-z0-9_]|-[A-Za-z0-9]|\\.[0-9])");
    private static final Pattern VIN = Pattern.compile("(?<![A-Z0-9])[A-HJ-NPR-Z0-9]{17}(?![A-Z0-9])");
    private static final Pattern ODOMETER_LABEL = Pattern.compile(
            "\\b(odometer|odometro|odo|kilometraje|kilometrage|mileage|recorrid[oa]|km totales|total km|distancia total)\\b");
    private static final Pattern NOT_ODOMETER = Pattern.compile(
            "\\b(since|desde|cleared|borrad[oa]s?|mil on|with mil|con mil|warm.?ups?|calentamientos?)\\b");
    private static final Pattern NUMBER_UNIT = Pattern.compile(
            "(?<![0-9A-Za-z])(\\d{1,3}(?:[.,  ]\\d{3})+|\\d{1,7})(?![0-9])\\s*(km|kms|kilometros|mi|mile|miles|millas)?\\b");
    private static final Pattern OBD1_LABELED = Pattern.compile(
            "\\b(?:trouble codes?|codes?|codigos?|dtcs?|fallas?|faults?)(?:[ a-z]{0,20}?)\\s*(?:#|no\\.|nro\\.?|n\u00ba|n\u00b0)?\\s*[:=\\-]?\\s*"
                    + "(\\d{2,4})(?![0-9]|[.,:/][0-9]|\\s*(?:(?:v|km|kms|mi|rpm|kpa|psi)\\b|%|\u00b0))");
    private static final Pattern OBD1_LEADING = Pattern.compile(
            "^\\s*[-*\u2022]?\\s*(\\d{2,4})(?![0-9]|[.,:/][0-9]|\\s*(?:(?:v|km|kms|mi|rpm|kpa|psi)\\b|%|\u00b0))");
    private static final Pattern STATUS_LABEL = Pattern.compile("^\\s*(status|estado|state|tipo|type)\\b");

    private static final Map<Pattern, ObdCodeStatus> STATUS_WORDS = new LinkedHashMap<>();

    static {
        STATUS_WORDS.put(Pattern.compile("\\b(pending|pendientes?)\\b"), ObdCodeStatus.PENDING);
        STATUS_WORDS.put(Pattern.compile("\\b(permanent|permanentes?)\\b"), ObdCodeStatus.PERMANENT);
        STATUS_WORDS.put(Pattern.compile("\\b(history|historial|historic|historicos?|historicas?)\\b"), ObdCodeStatus.HISTORY);
        STATUS_WORDS.put(Pattern.compile(
                "\\b(active|activos?|activas?|confirmed|confirmados?|confirmadas?|stored|almacenados?|almacenadas?|"
                        + "memorizados?|current|vigentes?)\\b"), ObdCodeStatus.ACTIVE);
    }

    private ObdReportParser() {
    }

    /** A code found in the report. */
    public record ParsedCode(String code, String faultByte, ObdCodeStatus status, String reportDescription) {
    }

    /** What the report says. */
    public record ParsedReport(List<ParsedCode> codes, String vin, Integer odometerKm) {

        public boolean noCodes() {
            return codes.isEmpty();
        }
    }

    /** OBD-II reading (the default protocol). */
    public static ParsedReport parse(String text) {
        return parse(text, ObdProtocol.OBD_II, Set.of());
    }

    /**
     * @param protocol   protocol of the vehicle: OBD-I also reads the make's numeric codes
     * @param knownObd1  OBD-I codes the catalog knows for the make (and year)
     */
    public static ParsedReport parse(String text, ObdProtocol protocol, Set<String> knownObd1) {
        boolean obd1 = protocol == ObdProtocol.OBD_I;
        Set<String> known = knownObd1 == null ? Set.of() : knownObd1;
        if (text == null || text.isBlank()) {
            return new ParsedReport(List.of(), null, null);
        }
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        Map<String, Found> codes = new LinkedHashMap<>();
        ObdCodeStatus section = null;
        Found last = null;
        String vinLabeled = null;
        String vinAny = null;
        Integer km = null;
        for (String raw : lines) {
            String line = raw.replace('\t', ' ');
            String folded = fold(line);
            List<Found> inLine = codesOf(line, folded, obd1, known);
            if (inLine.isEmpty()) {
                ObdCodeStatus status = statusNear(folded, folded.length() / 2);
                if (status != null) {
                    if (last != null && !last.ownLine && STATUS_LABEL.matcher(folded).find()) {
                        last.status = status;
                        last.ownLine = true;
                    } else if (!STATUS_LABEL.matcher(folded).find()) {
                        section = status;
                    }
                }
            }
            for (Found found : inLine) {
                if (found.status == null && section != null) {
                    found.status = section;
                }
                Found previous = codes.get(found.code);
                if (previous == null) {
                    if (codes.size() < MAX_CODES) {
                        codes.put(found.code, found);
                    }
                } else {
                    previous.merge(found);
                }
                last = codes.getOrDefault(found.code, found);
            }
            String upper = line.toUpperCase(Locale.ROOT);
            Matcher vin = VIN.matcher(upper);
            while (vin.find()) {
                String candidate = vin.group();
                if (!candidate.matches(".*[A-Z].*") || !candidate.matches(".*[0-9].*")) {
                    continue;
                }
                if (vinLabeled == null && (folded.contains("vin") || folded.contains("chasis") || folded.contains("chassis"))) {
                    vinLabeled = candidate;
                }
                if (vinAny == null) {
                    vinAny = candidate;
                }
            }
            if (km == null) {
                km = odometer(folded);
            }
        }
        List<ParsedCode> parsed = new ArrayList<>();
        for (Found found : codes.values()) {
            parsed.add(new ParsedCode(found.code, found.faultByte,
                    found.status == null ? ObdCodeStatus.UNKNOWN : found.status, found.description));
        }
        return new ParsedReport(List.copyOf(parsed), vinLabeled != null ? vinLabeled : vinAny, km);
    }

    private static List<Found> codesOf(String line, String folded, boolean obd1, Set<String> known) {
        List<Found> found = new ArrayList<>();
        Matcher matcher = CODE.matcher(line);
        while (matcher.find()) {
            String code = (matcher.group(1) + matcher.group(2) + matcher.group(3)).toUpperCase(Locale.ROOT);
            String suffix = matcher.group(4) != null ? matcher.group(4) : matcher.group(5);
            Found item = new Found(code, suffix == null ? null : suffix.toUpperCase(Locale.ROOT));
            item.start = matcher.start();
            item.end = matcher.end();
            found.add(item);
        }
        if (obd1) {
            obd1Codes(folded, known, found);
            found.sort(Comparator.comparingInt(item -> item.start));
        }
        for (int index = 0; index < found.size(); index++) {
            Found item = found.get(index);
            // folded keeps the positions of line (one char per char): see fold().
            item.status = statusNear(folded, (item.start + item.end) / 2);
            item.ownLine = item.status != null;
            int end = index + 1 < found.size() ? found.get(index + 1).start : line.length();
            item.description = description(line.substring(item.end, end));
            if (item.description == null && found.size() == 1) {
                // Columns in another order (description before the code): the text before the only code.
                item.description = description(line.substring(0, item.start));
            }
        }
        return found;
    }

    /** OBD-I numbers of a line: after a code label, or a known number opening the line or a cell. */
    private static void obd1Codes(String folded, Set<String> known, List<Found> found) {
        Matcher labeled = OBD1_LABELED.matcher(folded);
        while (labeled.find()) {
            addObd1(found, labeled.group(1), labeled.start(), labeled.end(1));
        }
        int offset = 0;
        for (String cell : folded.split("[,;|\\t]", -1)) {
            Matcher leading = OBD1_LEADING.matcher(cell);
            if (leading.find() && known.contains(leading.group(1))) {
                addObd1(found, leading.group(1), offset + leading.start(1), offset + leading.end(1));
            }
            offset += cell.length() + 1;
        }
    }

    private static void addObd1(List<Found> found, String code, int start, int end) {
        for (Found other : found) {
            if (start < other.end && end > other.start) {
                return;
            }
        }
        Found item = new Found(code, null);
        item.start = start;
        item.end = end;
        found.add(item);
    }

    /** Status word closest to {@code position}; null when the line has none. */
    private static ObdCodeStatus statusNear(String folded, int position) {
        ObdCodeStatus best = null;
        int distance = Integer.MAX_VALUE;
        for (Map.Entry<Pattern, ObdCodeStatus> entry : STATUS_WORDS.entrySet()) {
            Matcher matcher = entry.getKey().matcher(folded);
            while (matcher.find()) {
                int gap = Math.abs((matcher.start() + matcher.end()) / 2 - position);
                if (gap < distance) {
                    distance = gap;
                    best = entry.getValue();
                }
            }
        }
        return best;
    }

    /**
     * Free text the report puts after the code (its own description): the longest cell of the rest of the line once
     * the status words, brackets and separators are removed. Null when nothing readable is left.
     */
    static String description(String tail) {
        String best = null;
        for (String cell : tail.split("[,;|\\t\"]+")) {
            String text = cell;
            String folded = fold(text);
            for (Pattern pattern : STATUS_WORDS.keySet()) {
                Matcher matcher = pattern.matcher(folded);
                StringBuilder builder = new StringBuilder(text);
                List<int[]> spans = new ArrayList<>();
                while (matcher.find()) {
                    spans.add(new int[] {matcher.start(), matcher.end()});
                }
                for (int index = spans.size() - 1; index >= 0; index--) {
                    int[] span = spans.get(index);
                    builder.replace(span[0], span[1], " ".repeat(span[1] - span[0]));
                }
                text = builder.toString();
                folded = fold(text);
            }
            text = text.replaceAll("[\\[\\]()]", " ")
                    .replaceAll("(?i)\\b(status|estado|state|dtc|codigo|código|code)\\s*:?", " ")
                    .replaceAll("\\s+", " ")
                    .replaceAll("^[\\s:=\\-–—.]+|[\\s:=\\-–—]+$", "")
                    .trim();
            if (text.length() >= 4 && text.matches(".*\\p{L}{3,}.*") && (best == null || text.length() > best.length())) {
                best = text;
            }
        }
        if (best == null) {
            return null;
        }
        return best.length() > MAX_DESCRIPTION ? best.substring(0, MAX_DESCRIPTION).trim() : best;
    }

    /** Odometer of a line with an odometer label (never "distance since codes cleared"), in km. */
    static Integer odometer(String folded) {
        Matcher label = ODOMETER_LABEL.matcher(folded);
        if (!label.find() || NOT_ODOMETER.matcher(folded).find()) {
            return null;
        }
        Matcher number = NUMBER_UNIT.matcher(folded.substring(label.end()));
        while (number.find()) {
            String digits = number.group(1).replaceAll("[^0-9]", "");
            if (digits.isEmpty() || digits.length() > 7) {
                continue;
            }
            long value = Long.parseLong(digits);
            String unit = number.group(2);
            if (unit != null && unit.startsWith("m")) {
                value = Math.round(value * 1.609344);
            }
            if (value > 0 && value <= MAX_KM) {
                return (int) value;
            }
        }
        return null;
    }

    /** Lower case without accents, keeping one character per character so positions match the original line. */
    static String fold(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (char character : value.toCharArray()) {
            String base = Normalizer.normalize(String.valueOf(character), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
            builder.append(base.length() == 1 ? Character.toLowerCase(base.charAt(0)) : Character.toLowerCase(character));
        }
        return builder.toString();
    }

    private static final class Found {
        final String code;
        String faultByte;
        ObdCodeStatus status;
        boolean ownLine;
        String description;
        int start;
        int end;

        Found(String code, String faultByte) {
            this.code = code;
            this.faultByte = faultByte;
        }

        void merge(Found other) {
            if (faultByte == null) {
                faultByte = other.faultByte;
            }
            if (description == null) {
                description = other.description;
            }
            int mine = status == null ? 0 : status.precedence();
            int theirs = other.status == null ? 0 : other.status.precedence();
            if (theirs > mine) {
                status = other.status;
            }
        }
    }
}
