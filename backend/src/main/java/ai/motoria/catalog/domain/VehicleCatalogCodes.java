package ai.motoria.catalog.domain;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure rules of the canonical vehicle catalog (add-catalogo-vehiculos, design D2): stable codes, vehicle types and the
 * reading of the WMI (ISO 3780) from a VIN (ISO 3779). Copy of {@code VehicleCatalogCodes} of OMNIA
 * (add-omnia-catalogo-vehiculos-iso) with the SAME results, so a code computed here equals the one of OMNIA and of the
 * NEXUS broker. The letters that NFD does not decompose are written by code point to keep this file pure ASCII.
 * Tested without a database by {@code VehicleCatalogCodesTest}.
 */
public final class VehicleCatalogCodes {

    public static final Set<String> VEHICLE_TYPES = Set.of("AUTOMOVIL", "MOTOCICLETA", "CAMION", "AUTOBUS", "ESPECIAL");
    public static final Set<String> FUEL_TYPES = Set.of("GASOLINA", "DIESEL", "ELECTRICO", "HIBRIDO", "HIBRIDO_PHEV",
            "GLP", "GNC", "HIDROGENO", "OTRO");
    public static final Set<String> DRIVE_TYPES = Set.of("4X2", "4X4", "AWD", "FWD", "RWD");
    public static final Set<String> TRANSMISSIONS = Set.of("MANUAL", "AUTOMATICA", "CVT", "DCT");

    /** Sharp s, AE ligature, L with stroke and O with stroke, which NFD keeps as one letter (same table as OMNIA). */
    private static final String SHARP_S = String.valueOf((char) 0xDF);
    private static final String AE_UPPER = String.valueOf((char) 0xC6);
    private static final String AE_LOWER = String.valueOf((char) 0xE6);
    private static final String L_STROKE_UPPER = String.valueOf((char) 0x141);
    private static final String L_STROKE_LOWER = String.valueOf((char) 0x142);
    private static final String O_STROKE_UPPER = String.valueOf((char) 0xD8);
    private static final String O_STROKE_LOWER = String.valueOf((char) 0xF8);

    /** Vehicle type of NHTSA vPIC (VehicleTypeName) to the canonical type; null when it is not one (trailers). */
    private static final Map<String, String> VPIC_TYPES = Map.of(
            "passenger car", "AUTOMOVIL",
            "multipurpose passenger vehicle (mpv)", "AUTOMOVIL",
            "truck", "CAMION",
            "bus", "AUTOBUS",
            "motorcycle", "MOTOCICLETA",
            "low speed vehicle (lsv)", "ESPECIAL",
            "incomplete vehicle", "ESPECIAL",
            "off road vehicle", "ESPECIAL",
            "off-road vehicle", "ESPECIAL");

    private static final String TRANSLIT_LETTERS = "ABCDEFGHJKLMNPRSTUVWXYZ";
    private static final int[] TRANSLIT_VALUES = {1, 2, 3, 4, 5, 6, 7, 8, 1, 2, 3, 4, 5, 7, 9, 2, 3, 4, 5, 6, 7, 8, 9};
    private static final int[] WEIGHTS = {8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2};

    private VehicleCatalogCodes() {
    }

    /**
     * Normalizes a name into a code: sharp s to SS, AE ligature to AE, L and O with stroke to L and O, no diacritics,
     * upper case, only A-Z and 0-9; any other character separates with one hyphen (never repeated nor at the ends).
     * "Mercedes-Benz" gives MERCEDES-BENZ and "Clase C 200" gives CLASE-C-200. Null or without useful characters gives
     * null.
     */
    public static String slug(String name) {
        if (name == null) {
            return null;
        }
        String pre = name.replace(SHARP_S, "ss").replace(AE_UPPER, "AE").replace(AE_LOWER, "ae")
                .replace(L_STROKE_UPPER, "L").replace(L_STROKE_LOWER, "l")
                .replace(O_STROKE_UPPER, "O").replace(O_STROKE_LOWER, "o");
        String normalized = Normalizer.normalize(pre, Normalizer.Form.NFD).toUpperCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder();
        boolean separator = false;
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) {
                continue;
            }
            boolean useful = (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
            if (useful) {
                if (separator && builder.length() > 0) {
                    builder.append('-');
                }
                builder.append(c);
                separator = false;
            } else {
                separator = true;
            }
        }
        return builder.length() == 0 ? null : builder.toString();
    }

    /** Code of a make. */
    public static String makeCode(String makeName) {
        return slug(makeName);
    }

    /** Code of a model: {@code <make>.<model>}. */
    public static String modelCode(String makeCode, String modelName) {
        String model = slug(modelName);
        if (makeCode == null || makeCode.isBlank() || model == null) {
            return null;
        }
        return makeCode + "." + model;
    }

    /** Code of a version: {@code <model>.<year from>.<version>}. */
    public static String versionCode(String modelCode, int yearFrom, String versionName) {
        String version = slug(versionName);
        if (modelCode == null || modelCode.isBlank() || version == null) {
            return null;
        }
        return modelCode + "." + yearFrom + "." + version;
    }

    /** Make part of a model or version code; null for null. */
    public static String makeOf(String code) {
        if (code == null) {
            return null;
        }
        int dot = code.indexOf('.');
        return dot < 0 ? code : code.substring(0, dot);
    }

    /** Canonical type from the VehicleTypeName of vPIC; null when it is not a type of the catalog (Trailer). */
    public static String fromVpicType(String vpicType) {
        if (vpicType == null) {
            return null;
        }
        return VPIC_TYPES.get(vpicType.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Normalized value of a closed list (upper case, trimmed); null when empty.
     *
     * @throws IllegalArgumentException when the value is not in the list
     */
    public static String oneOf(Object value, Set<String> allowed, String field) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim().toUpperCase(Locale.ROOT);
        if (text.isEmpty()) {
            return null;
        }
        if (!allowed.contains(text)) {
            throw new IllegalArgumentException(field + " invalid: " + text);
        }
        return text;
    }

    /** Normalized VIN (upper case, without spaces nor hyphens); null unless it has 17 valid characters (no I, O, Q). */
    public static String normalizeVin(String vin) {
        if (vin == null) {
            return null;
        }
        StringBuilder builder = new StringBuilder();
        for (char c : vin.toUpperCase(Locale.ROOT).toCharArray()) {
            if (c == ' ' || c == '-') {
                continue;
            }
            builder.append(c);
        }
        String value = builder.toString();
        if (value.length() != 17) {
            return null;
        }
        for (char c : value.toCharArray()) {
            if (!validVinChar(c)) {
                return null;
            }
        }
        return value;
    }

    static boolean validVinChar(char c) {
        return ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) && c != 'I' && c != 'O' && c != 'Q';
    }

    /**
     * WMI candidates of a VIN or of a prefix of at least 3 characters, from the most specific to the most general: when
     * the third character is 9 (low volume manufacturer, ISO 3780) and the VIN is long enough, first the 3 first
     * characters plus positions 12 to 14; then the 3 first characters.
     */
    public static List<String> wmiCandidates(String vinOrPrefix) {
        if (vinOrPrefix == null) {
            return List.of();
        }
        String value = vinOrPrefix.trim().toUpperCase(Locale.ROOT).replace("-", "").replace(" ", "");
        if (value.length() < 3) {
            return List.of();
        }
        for (int i = 0; i < Math.min(value.length(), 17); i++) {
            if (!validVinChar(value.charAt(i))) {
                return List.of();
            }
        }
        String three = value.substring(0, 3);
        if (value.length() == 6 && value.charAt(2) == '9') {
            // The WMI key alone of a low volume manufacturer (positions 1 to 3 plus 12 to 14), as the portal sends it.
            return List.of(value, three);
        }
        if (value.length() >= 14 && value.charAt(2) == '9') {
            return List.of(three + value.substring(11, 14), three);
        }
        return List.of(three);
    }

    /**
     * Region of manufacture by the first character of the VIN (ISO 3780, administered by SAE): A-H AFRICA, J-R ASIA,
     * S-Z EUROPA, 1-5 NORTEAMERICA, 6-7 OCEANIA, 8, 9 and 0 SUDAMERICA.
     */
    public static String region(String vinOrPrefix) {
        if (vinOrPrefix == null || vinOrPrefix.isBlank()) {
            return null;
        }
        char c = vinOrPrefix.trim().toUpperCase(Locale.ROOT).charAt(0);
        if (c >= 'A' && c <= 'H') {
            return "AFRICA";
        }
        if (c >= 'J' && c <= 'R') {
            return "ASIA";
        }
        if (c >= 'S' && c <= 'Z') {
            return "EUROPA";
        }
        if (c >= '1' && c <= '5') {
            return "NORTEAMERICA";
        }
        if (c == '6' || c == '7') {
            return "OCEANIA";
        }
        if (c == '8' || c == '9' || c == '0') {
            return "SUDAMERICA";
        }
        return null;
    }

    /**
     * Check digit (position 9) of 49 CFR 565.15, required in North America and optional elsewhere, so it is only
     * informed. Null when the VIN is not valid.
     */
    public static Boolean checkDigitValid(String vin) {
        String value = normalizeVin(vin);
        if (value == null) {
            return null;
        }
        int sum = 0;
        for (int i = 0; i < 17; i++) {
            char c = value.charAt(i);
            int digit = c >= '0' && c <= '9' ? c - '0' : TRANSLIT_VALUES[TRANSLIT_LETTERS.indexOf(c)];
            sum += digit * WEIGHTS[i];
        }
        int rest = sum % 11;
        char expected = rest == 10 ? 'X' : (char) ('0' + rest);
        return value.charAt(8) == expected;
    }
}
