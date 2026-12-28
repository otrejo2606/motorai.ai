package ai.motoria.parts.service;

import ai.motoria.parts.domain.DriveRequirement;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.VehicleFit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reads the CSV of products of a store (add-marketplace-accesorios). «categoria» is the code of a category (without it
 * the row is a tire); «atributos» holds the category attributes as {@code clave=valor;clave=valor}; «compatible» the
 * vehicles as {@code MAKE.MODEL:2014-2019|MAKE}, or «universal» = si. add-accesorios-compatibles: «traccion» (4x4,
 * 4x4_baja or awd), «carrocerias» ({@code SUV|PICKUP}) and «nota_ajuste» (short note the buyer sees); for wheels the
 * «atributos» carry diameter, width, bolt pattern, offset and center bore ({@code centerBore=106.1}). First row: the column names (Spanish, any order;
 * separator comma or semicolon); quoted cells with "" for a quote. Each row becomes a map from column name to value;
 * the validation of the values is done by the service with the rules of the offer.
 */
public final class OfferCsv {

    public static final List<String> COLUMNS = List.of("sku", "categoria", "condicion", "marca", "linea", "medida", "ancho", "perfil", "rin",
            "indice_carga", "indice_velocidad", "uso", "anio_dot", "garantia_meses", "precio", "existencias",
            "instalacion", "retiro", "envio", "precio_instalacion", "precio_alineacion", "precio_envio", "provincia",
            "canton", "descripcion", "atributos", "universal", "compatible", "traccion", "carrocerias",
            "nota_ajuste");

    public static final Set<String> REQUIRED = Set.of("sku", "marca", "linea", "precio", "existencias", "provincia",
            "canton");

    public record Row(int line, Map<String, String> values) {
    }

    /** Header problems (unknown or missing columns) or the rows. */
    public record Parsed(List<String> errors, List<Row> rows) {
    }

    private OfferCsv() {
    }

    public static Parsed parse(String text, int maxRows) {
        String clean = text == null ? "" : text.replace("\uFEFF", "");
        List<List<String>> records = records(clean);
        if (records.isEmpty()) {
            return new Parsed(List.of("PARTS_CSV_EMPTY"), List.of());
        }
        List<String> header = records.get(0).stream().map(OfferCsv::column).toList();
        List<String> errors = new ArrayList<>();
        for (String name : header) {
            if (!name.isEmpty() && !COLUMNS.contains(name)) {
                errors.add("PARTS_CSV_UNKNOWN_COLUMN:" + name);
            }
        }
        for (String name : REQUIRED) {
            if (!header.contains(name)) {
                errors.add("PARTS_CSV_MISSING_COLUMN:" + name);
            }
        }
        if (!header.contains("categoria") && !header.contains("medida") && !(header.contains("ancho")
                && header.contains("perfil") && header.contains("rin"))) {
            errors.add("PARTS_CSV_MISSING_COLUMN:medida");
        }
        if (records.size() - 1 > maxRows) {
            errors.add("PARTS_CSV_TOO_MANY_ROWS:" + maxRows);
        }
        if (!errors.isEmpty()) {
            return new Parsed(errors, List.of());
        }
        List<Row> rows = new ArrayList<>();
        for (int i = 1; i < records.size(); i++) {
            List<String> cells = records.get(i);
            if (cells.stream().allMatch(String::isBlank)) {
                continue;
            }
            Map<String, String> values = new LinkedHashMap<>();
            for (int c = 0; c < header.size(); c++) {
                if (!header.get(c).isEmpty()) {
                    values.put(header.get(c), c < cells.size() ? cells.get(c).strip() : "");
                }
            }
            rows.add(new Row(i + 1, values));
        }
        return new Parsed(List.of(), rows);
    }

    private static String column(String name) {
        String plain = java.text.Normalizer.normalize(name.strip().toLowerCase(Locale.ROOT),
                java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.replace(' ', '_');
    }

    /** Splits the text in records with the separator of the header (comma or semicolon). */
    static List<List<String>> records(String text) {
        int firstLine = text.indexOf('\n');
        String head = firstLine < 0 ? text : text.substring(0, firstLine);
        char separator = head.chars().filter(ch -> ch == ';').count() > head.chars().filter(ch -> ch == ',').count()
                ? ';' : ',';
        List<List<String>> records = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    cell.append(ch);
                }
            } else if (ch == '"' && cell.length() == 0) {
                quoted = true;
            } else if (ch == separator) {
                current.add(cell.toString());
                cell.setLength(0);
            } else if (ch == '\n') {
                current.add(cell.toString());
                cell.setLength(0);
                records.add(current);
                current = new ArrayList<>();
            } else if (ch != '\r') {
                cell.append(ch);
            }
        }
        if (cell.length() > 0 || !current.isEmpty()) {
            current.add(cell.toString());
            records.add(current);
        }
        return records;
    }

    /** sí/si/x/1/true/yes → true; no/0/false/empty → false; anything else null. */
    public static Boolean bool(String value) {
        String v = value == null ? "" : java.text.Normalizer.normalize(value.strip().toLowerCase(Locale.ROOT),
                java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return switch (v) {
            case "si", "x", "1", "true", "yes", "s" -> true;
            case "", "no", "0", "false", "n" -> false;
            default -> null;
        };
    }

    /** «clave=valor;clave=valor» (also «|» between pairs). */
    public static Map<String, String> attributes(String value) {
        Map<String, String> values = new LinkedHashMap<>();
        if (value == null || value.isBlank()) {
            return values;
        }
        for (String pair : value.split("[;|]")) {
            if (pair.isBlank()) {
                continue;
            }
            int equals = pair.indexOf('=');
            if (equals <= 0) {
                throw new IllegalArgumentException("attributes");
            }
            values.put(pair.substring(0, equals).strip(), pair.substring(equals + 1).strip());
        }
        return values;
    }

    /** Compatibility requirements of a row: traction, body types and the fitting note. */
    public record Requirements(DriveRequirement drive, List<String> bodyTypes, String note) {

        public void applyTo(PartOffer offer) {
            offer.requirements(drive, bodyTypes, note);
        }
    }

    /** @throws IllegalArgumentException «requiredDrive», «bodyTypes» or «fitNote» */
    public static Requirements requirements(Map<String, String> values) {
        DriveRequirement drive = DriveRequirement.parse(values.get("traccion"));
        List<String> bodies = new ArrayList<>();
        String text = values.getOrDefault("carrocerias", "");
        for (String part : text.split("[|;]")) {
            String clean = part.strip().toUpperCase(Locale.ROOT);
            if (clean.isEmpty()) {
                continue;
            }
            if (!clean.matches("[A-Z_]{2,30}")) {
                throw new IllegalArgumentException("bodyTypes");
            }
            bodies.add(clean);
        }
        String note = values.get("nota_ajuste");
        if (note != null && note.strip().length() > 120) {
            throw new IllegalArgumentException("fitNote");
        }
        return new Requirements(drive, bodies, note);
    }

    /** «MITSUBISHI.OUTLANDER:2013-2021|TOYOTA» → vehicles (make, optional model and years). */
    public static List<VehicleFit> fits(String value) {
        List<VehicleFit> fits = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return fits;
        }
        for (String part : value.split("\\|")) {
            String clean = part.strip();
            if (clean.isEmpty()) {
                continue;
            }
            String code = clean;
            Integer from = null;
            Integer to = null;
            int colon = clean.indexOf(':');
            if (colon > 0) {
                code = clean.substring(0, colon).strip();
                String[] years = clean.substring(colon + 1).split("-");
                try {
                    from = Integer.valueOf(years[0].strip());
                    to = years.length > 1 ? Integer.valueOf(years[1].strip()) : from;
                } catch (NumberFormatException exception) {
                    throw new IllegalArgumentException("compat");
                }
            }
            int dot = code.indexOf('.');
            String make = dot > 0 ? code.substring(0, dot) : code;
            fits.add(new VehicleFit(make, dot > 0 ? code : null, from, to));
        }
        return fits;
    }
}
