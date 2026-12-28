package ai.motoria.catalog.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Keys of the reference fuel consumption ({@code catalog.fuel_economy}, V123). The make is the catalog code
 * ({@link VehicleCatalogCodes#slug}); the model is a key without the tokens that do not tell models apart (drive, body,
 * hybrid variant) and without the make at the start, so "RAV4 Hybrid AWD" and "RAV4" share the key RAV4, "F-150" and
 * "F150 Pickup 2WD" share F150 and "Mazda3" and "3" share 3. The SAME rules are written in
 * {@code backend/scripts/generar_consumo_epa.py}, which generates the rows: change both together. Pure, tested by
 * {@code FuelEconomyKeysTest}.
 */
public final class FuelEconomyKeys {

    /** Same list as NOISE of generar_consumo_epa.py. */
    static final Set<String> NOISE = Set.of(
            "2WD", "4WD", "AWD", "FWD", "RWD", "4X4", "4X2",
            "2DR", "3DR", "4DR", "5DR", "2DOOR", "3DOOR", "4DOOR", "5DOOR",
            "PICKUP", "WAGON", "SEDAN", "HATCHBACK", "COUPE", "CONVERTIBLE", "CABRIOLET", "CAB", "CHASSIS",
            "HYBRID", "PLUGIN", "PHEV", "FFV", "BIFUEL", "CNG", "LPG", "ELECTRIC", "EV");

    private static final Pattern PLUG_IN = Pattern.compile("(?i)plug[- ]?in");
    private static final Pattern BI_FUEL = Pattern.compile("(?i)bi[- ]?fuel");
    private static final Pattern DOORS = Pattern.compile("(?i)\\b([2-5])[- ]?(door|dr)\\b");

    private FuelEconomyKeys() {
    }

    /** Code of the make; null without useful characters. */
    public static String makeCode(String make) {
        return VehicleCatalogCodes.slug(make);
    }

    /**
     * Useful tokens of the model, in order: without noise and without the make at the start. Empty for a null or
     * empty name. A name made only of noise keeps its tokens (a model called "Hybrid" is still a model).
     */
    public static List<String> modelTokens(String make, String model) {
        if (model == null) {
            return List.of();
        }
        String raw = PLUG_IN.matcher(model).replaceAll("plugin");
        raw = BI_FUEL.matcher(raw).replaceAll("bifuel");
        raw = DOORS.matcher(raw).replaceAll("$1dr");
        List<String> tokens = tokens(raw);
        List<String> useful = new ArrayList<>();
        for (String token : tokens) {
            if (!NOISE.contains(token)) {
                useful.add(token);
            }
        }
        if (useful.isEmpty()) {
            useful = new ArrayList<>(tokens);
        }
        List<String> makeTokens = tokens(make);
        if (!makeTokens.isEmpty() && useful.size() > makeTokens.size()
                && useful.subList(0, makeTokens.size()).equals(makeTokens)) {
            useful = new ArrayList<>(useful.subList(makeTokens.size(), useful.size()));
        } else if (!makeTokens.isEmpty() && !useful.isEmpty()) {
            String joined = String.join("", makeTokens);
            String first = useful.get(0);
            if (first.startsWith(joined) && first.length() > joined.length()) {
                useful.set(0, first.substring(joined.length()));
            }
        }
        return List.copyOf(useful);
    }

    /** Key of the model: its useful tokens joined without separator; null without useful characters. */
    public static String modelKey(String make, String model) {
        List<String> tokens = modelTokens(make, model);
        return tokens.isEmpty() ? null : String.join("", tokens);
    }

    /**
     * Keys to try for a model name typed freely, from the whole name to its first token ("Hilux SR5" gives HILUXSR5
     * and HILUX). Only the first one is the model itself; the others are an approximation and must be shown as such.
     */
    public static List<String> candidateKeys(String make, String model) {
        List<String> tokens = modelTokens(make, model);
        List<String> keys = new ArrayList<>();
        for (int size = tokens.size(); size >= 1; size--) {
            keys.add(String.join("", tokens.subList(0, size)));
        }
        return keys;
    }

    private static List<String> tokens(String name) {
        String slug = VehicleCatalogCodes.slug(name);
        return slug == null ? List.of() : List.of(slug.toUpperCase(Locale.ROOT).split("-"));
    }
}
