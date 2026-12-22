package ai.motoria.vehicle.integration;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lenient reading of the fiscal value (Hacienda) in the Credid vehicle report (add-valor-fiscal-estadisticas, D1).
 * The field is configurable (motoria.vehicle.registry.credid.fiscal-value-field, a dotted path inside "Dato"; empty
 * means the value is not kept) because its type is not confirmed: it may come as a number or as text, with or without
 * the colón sign and with Costa Rican ("7.500.000,50", "7 500 000") or English ("7,500,000.50") separators. Anything
 * that is not a positive amount is ignored (null), never an error: the fiscal value is an extra, not a registry datum.
 */
public final class FiscalValueReader {

    /** Upper bound of a sensible fiscal value in colones (one hundred billion): beyond it the reading is suspect. */
    static final BigDecimal MAX_AMOUNT = new BigDecimal("100000000000");

    private static final Pattern DIGITS = Pattern.compile("\\d+(\\.\\d+)?");

    private FiscalValueReader() {
    }

    /**
     * @param data the "Dato" object of the answer
     * @param path dotted path of the field inside it (for example "ValorHacienda" or "Valores.Fiscal"); blank: not kept
     */
    public static BigDecimal read(JsonNode data, String path) {
        if (data == null || path == null || path.isBlank()) {
            return null;
        }
        JsonNode node = data;
        for (String part : path.trim().split("\\.")) {
            if (part.isBlank()) {
                return null;
            }
            node = node.path(part.trim());
        }
        if (node.isNumber()) {
            return sensible(node.decimalValue());
        }
        if (node.isTextual()) {
            return parse(node.asText());
        }
        return null;
    }

    /**
     * Amount written as text. The separator that appears last is the decimal one when both appear; a single kind of
     * separator is a thousands separator when it repeats or is followed by exactly three digits, else the decimal one.
     */
    public static BigDecimal parse(String text) {
        if (text == null) {
            return null;
        }
        String cleaned = text.trim().toUpperCase(Locale.ROOT)
                .replace("CRC", "")
                .replace("₡", "")
                .replace("¢", "")
                .replace("\u00a0", "")
                .replace("\u202f", "")
                .replace(" ", "")
                .replace("'", "");
        if (cleaned.isEmpty() || cleaned.startsWith("-")) {
            return null;
        }
        int lastDot = cleaned.lastIndexOf('.');
        int lastComma = cleaned.lastIndexOf(',');
        String normalized;
        if (lastDot >= 0 && lastComma >= 0) {
            char decimal = lastDot > lastComma ? '.' : ',';
            char thousands = decimal == '.' ? ',' : '.';
            normalized = cleaned.replace(String.valueOf(thousands), "").replace(decimal, '.');
        } else if (lastDot >= 0 || lastComma >= 0) {
            char separator = lastDot >= 0 ? '.' : ',';
            int count = cleaned.length() - cleaned.replace(String.valueOf(separator), "").length();
            int last = Math.max(lastDot, lastComma);
            boolean thousands = count > 1 || cleaned.length() - last - 1 == 3;
            normalized = thousands ? cleaned.replace(String.valueOf(separator), "")
                    : cleaned.replace(separator, '.');
        } else {
            normalized = cleaned;
        }
        if (!DIGITS.matcher(normalized).matches()) {
            return null;
        }
        return sensible(new BigDecimal(normalized));
    }

    private static BigDecimal sensible(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            return null;
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
