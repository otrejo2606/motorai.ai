package ai.motoria.notary.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text of the deed drafts (add-modulo-notarios D8). Pure.
 * <ul>
 *     <li>Templates use variables {@code {{vendedor.nombre}}}; a known variable without a value prints
 *     {@code [vendedor.cedula pendiente]} so the notary sees what is missing; an unknown one is rejected.</li>
 *     <li>The body is restricted Markdown: paragraphs, {@code #}/{@code ##} headings, {@code **bold**},
 *     {@code *italic*} and {@code - } items. HTML tags are rejected; nothing is ever rendered as HTML.</li>
 * </ul>
 */
public final class DeedText {

    public static final int MAX_LENGTH = 60_000;

    /** Variables the templates may use, with their meaning (shown in the template editor). */
    public static final List<String> VARIABLES = List.of(
            "expediente.numero", "fecha",
            "notaria.nombre", "notaria.oficina", "notaria.provincia",
            "vendedor.nombre", "vendedor.tipo_identificacion", "vendedor.cedula",
            "comprador.nombre", "comprador.tipo_identificacion", "comprador.cedula",
            "vehiculo.placa", "vehiculo.marca", "vehiculo.estilo", "vehiculo.modelo", "vehiculo.anio", "vehiculo.vin",
            "vehiculo.motor", "vehiculo.color",
            "precio.numero", "precio.letras", "valor_fiscal.numero", "forma_de_pago");

    private static final Pattern VARIABLE = Pattern.compile("\\{\\{\\s*([a-z_]+(?:\\.[a-z_]+)?)\\s*}}");
    private static final Pattern HTML_TAG = Pattern.compile("</?[a-zA-Z!?]");

    private DeedText() {
    }

    /** Problems of a template or draft body, empty when valid. */
    public static List<String> problems(String body) {
        List<String> problems = new ArrayList<>();
        if (body == null || body.isBlank()) {
            problems.add("empty");
            return problems;
        }
        if (body.length() > MAX_LENGTH) {
            problems.add("too long");
        }
        if (HTML_TAG.matcher(body).find()) {
            problems.add("HTML is not allowed");
        }
        Set<String> unknown = new LinkedHashSet<>();
        Matcher matcher = VARIABLE.matcher(body);
        while (matcher.find()) {
            if (!VARIABLES.contains(matcher.group(1))) {
                unknown.add(matcher.group(1));
            }
        }
        if (!unknown.isEmpty()) {
            problems.add("unknown variables: " + String.join(", ", unknown));
        }
        return problems;
    }

    /** Replaces the variables; values are plain text (Markdown markers in values are neutralized). */
    public static String render(String template, Map<String, String> values) {
        Matcher matcher = VARIABLE.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = values.get(key);
            String text = value == null || value.isBlank() ? "[" + key + " pendiente]" : neutral(value.trim());
            matcher.appendReplacement(out, Matcher.quoteReplacement(text));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** The placeholders left by {@link #render}: data still to be completed by the notary. */
    public static List<String> pending(String body) {
        List<String> pending = new ArrayList<>();
        Matcher matcher = Pattern.compile("\\[([a-z_.]+) pendiente]").matcher(body);
        while (matcher.find()) {
            if (!pending.contains(matcher.group(1))) {
                pending.add(matcher.group(1));
            }
        }
        return pending;
    }

    private static String neutral(String value) {
        return value.replace("*", "").replace("{{", "").replace("}}", "").replace("\n", " ").replace("#", "");
    }

    /** Plain text of the restricted Markdown, one block per line, for the PDF and the diff. */
    public static List<Block> blocks(String body) {
        List<Block> blocks = new ArrayList<>();
        for (String raw : body.replace("\r\n", "\n").split("\n")) {
            String line = raw.strip();
            if (line.isEmpty()) {
                blocks.add(new Block(Block.Kind.SPACE, ""));
            } else if (line.startsWith("## ")) {
                blocks.add(new Block(Block.Kind.SUBHEADING, line.substring(3).strip()));
            } else if (line.startsWith("# ")) {
                blocks.add(new Block(Block.Kind.HEADING, line.substring(2).strip()));
            } else if (line.startsWith("- ")) {
                blocks.add(new Block(Block.Kind.ITEM, line.substring(2).strip()));
            } else {
                blocks.add(new Block(Block.Kind.PARAGRAPH, line));
            }
        }
        return blocks;
    }

    /** A block of the restricted Markdown; its text may still carry {@code **} and {@code *} markers. */
    public record Block(Kind kind, String text) {
        public enum Kind { HEADING, SUBHEADING, PARAGRAPH, ITEM, SPACE }
    }

    /** Spans of a line: bold and italic markers. */
    public static List<Span> spans(String line) {
        List<Span> spans = new ArrayList<>();
        int index = 0;
        StringBuilder current = new StringBuilder();
        boolean bold = false;
        boolean italic = false;
        while (index < line.length()) {
            if (line.startsWith("**", index)) {
                flush(spans, current, bold, italic);
                bold = !bold;
                index += 2;
            } else if (line.charAt(index) == '*') {
                flush(spans, current, bold, italic);
                italic = !italic;
                index++;
            } else {
                current.append(line.charAt(index));
                index++;
            }
        }
        flush(spans, current, bold, italic);
        return spans;
    }

    private static void flush(List<Span> spans, StringBuilder current, boolean bold, boolean italic) {
        if (!current.isEmpty()) {
            spans.add(new Span(current.toString(), bold, italic));
            current.setLength(0);
        }
    }

    public record Span(String text, boolean bold, boolean italic) {
    }

    /** Amount in colones written in Spanish capitals, as deeds write prices: DIECIOCHO MILLONES QUINIENTOS MIL COLONES. */
    public static String colonesInWords(BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        long whole = amount.setScale(0, RoundingMode.DOWN).longValueExact();
        String words = whole == 0 ? "cero" : words(whole);
        return (words + (whole == 1 ? " colón" : " colones")).toUpperCase(Locale.ROOT);
    }

    /** ₡18 500 000 with thin spaces, as the portal shows amounts. */
    public static String colones(BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        String digits = amount.setScale(0, RoundingMode.HALF_UP).toPlainString();
        StringBuilder grouped = new StringBuilder();
        int count = 0;
        for (int index = digits.length() - 1; index >= 0; index--) {
            grouped.insert(0, digits.charAt(index));
            if (++count % 3 == 0 && index > 0 && digits.charAt(index - 1) != '-') {
                grouped.insert(0, ' ');
            }
        }
        return "₡" + grouped;
    }

    private static final String[] UNITS = {"", "un", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho",
            "nueve", "diez", "once", "doce", "trece", "catorce", "quince", "dieciséis", "diecisiete", "dieciocho",
            "diecinueve", "veinte", "veintiún", "veintidós", "veintitrés", "veinticuatro", "veinticinco", "veintiséis",
            "veintisiete", "veintiocho", "veintinueve"};
    private static final String[] TENS = {"", "", "", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta",
            "ochenta", "noventa"};
    private static final String[] HUNDREDS = {"", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos",
            "seiscientos", "setecientos", "ochocientos", "novecientos"};

    static String words(long number) {
        if (number >= 1_000_000_000_000L) {
            throw new IllegalArgumentException("amount too large");
        }
        StringBuilder out = new StringBuilder();
        long millions = number / 1_000_000;
        long thousands = (number / 1000) % 1000;
        long rest = number % 1000;
        if (millions > 0) {
            out.append(millions == 1 ? "un millón" : below1000Thousands(millions) + " millones");
        }
        if (thousands > 0) {
            append(out, thousands == 1 ? "mil" : below1000(thousands) + " mil");
        }
        if (rest > 0) {
            append(out, below1000(rest));
        }
        return out.toString();
    }

    private static String below1000Thousands(long number) {
        if (number < 1000) {
            return below1000(number);
        }
        long thousands = number / 1000;
        long rest = number % 1000;
        String head = thousands == 1 ? "mil" : below1000(thousands) + " mil";
        return rest == 0 ? head : head + " " + below1000(rest);
    }

    private static void append(StringBuilder out, String part) {
        if (!out.isEmpty()) {
            out.append(' ');
        }
        out.append(part);
    }

    private static String below1000(long number) {
        if (number == 100) {
            return "cien";
        }
        int hundreds = (int) (number / 100);
        int rest = (int) (number % 100);
        StringBuilder out = new StringBuilder(HUNDREDS[hundreds]);
        if (rest > 0) {
            append(out, below100(rest));
        }
        return out.toString();
    }

    private static String below100(int number) {
        if (number < 30) {
            return UNITS[number];
        }
        int tens = number / 10;
        int units = number % 10;
        return units == 0 ? TENS[tens] : TENS[tens] + " y " + UNITS[units];
    }
}
