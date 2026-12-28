package ai.motoria.common.file;

/**
 * Text cells of the CSV files the backend exports (audit B2). A spreadsheet must never read a cell as a formula nor
 * split it: control characters other than tab, CR and LF are removed; a cell that starts with {@code = + - @}, tab or
 * CR gets a leading apostrophe; and a cell is quoted (inner quotes doubled) when it was neutralized or holds the
 * separator, a quote, CR, LF or tab.
 */
public final class CsvCells {

    private static final String FORMULA_START = "=+-@\t\r";

    private CsvCells() {
    }

    /** A text cell of a comma separated file; empty for null. */
    public static String cell(String value) {
        return cell(value, ',');
    }

    public static String cell(String value, char separator) {
        if (value == null) {
            return "";
        }
        StringBuilder clean = new StringBuilder(value.length() + 1);
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            boolean control = (character < 0x20 && character != '\t' && character != '\r' && character != '\n')
                    || (character >= 0x7f && character <= 0x9f);
            if (!control) {
                clean.append(character);
            }
        }
        boolean neutralized = clean.length() > 0 && FORMULA_START.indexOf(clean.charAt(0)) >= 0;
        if (neutralized) {
            clean.insert(0, '\'');
        }
        String text = clean.toString();
        boolean quote = neutralized || text.indexOf(separator) >= 0 || text.indexOf('"') >= 0 || text.indexOf('\n') >= 0
                || text.indexOf('\r') >= 0 || text.indexOf('\t') >= 0;
        return quote ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }
}
