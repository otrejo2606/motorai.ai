package ai.motoria.highend.domain;

import ai.motoria.common.port.ListingSegmentPort;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Rules of «Gama alta» (add-gama-alta-coleccion), all managed in the backoffice. A listing of a car or a van is high-end
 * when ANY route applies; the price is never a requirement:
 * <ol>
 *     <li>{@code premiumMakes}: a premium make is always high-end, whatever its price or year (a Mercedes-Benz C200
 *     AMG 2013 under the threshold is high-end);</li>
 *     <li>{@code modelRules} ({@code MAKE:MODEL}) and {@code versionKeywords} (AMG, RS, Raptor, Limited...): a sport
 *     or luxury line of any make, read in the model, the catalog version and the title;</li>
 *     <li>{@code priceThresholdCrc}: an extra route for generalist makes (a full Hilux, a Land Cruiser), with prices
 *     in dollars converted with the system's exchange rate.</li>
 * </ol>
 * The backoffice can still include or exclude a listing by hand (see {@link #decide}).
 */
public record SegmentRuleSet(List<String> premiumMakes, List<String> modelRules, List<String> versionKeywords,
                             boolean priceRuleEnabled, BigDecimal priceThresholdCrc, BigDecimal usdCrcRate) {

    /** Kinds of vehicle the segment applies to. Motorcycles, ATVs, trucks and motorhomes are left out. */
    static final Set<String> CATEGORIES = Set.of("CAR", "VAN");

    public SegmentRuleSet {
        premiumMakes = premiumMakes == null ? List.of() : List.copyOf(premiumMakes);
        modelRules = modelRules == null ? List.of() : List.copyOf(modelRules);
        versionKeywords = versionKeywords == null ? List.of() : List.copyOf(versionKeywords);
    }

    /** What the rules say, before any manual decision. */
    public Evaluation evaluate(ListingSegmentPort.Facts facts) {
        if (facts.category() != null && !CATEGORIES.contains(facts.category())) {
            return new Evaluation(EnumSet.noneOf(SegmentReason.class), null);
        }
        EnumSet<SegmentReason> reasons = EnumSet.noneOf(SegmentReason.class);
        List<String> matched = new ArrayList<>();
        String make = makeKey(facts);
        for (String premium : premiumMakes) {
            if (!make.isEmpty() && make.equals(slug(premium))) {
                reasons.add(SegmentReason.MAKE);
                matched.add(premium);
                break;
            }
        }
        String model = modelKey(facts);
        for (String rule : modelRules) {
            int separator = rule.indexOf(':');
            if (separator <= 0) {
                continue;
            }
            String ruleMake = slug(rule.substring(0, separator));
            String ruleModel = slug(rule.substring(separator + 1));
            if (!ruleModel.isEmpty() && make.equals(ruleMake)
                    && (model.equals(ruleModel) || model.startsWith(ruleModel + "-"))) {
                reasons.add(SegmentReason.MODEL);
                matched.add(rule);
                break;
            }
        }
        String text = words(String.join(" ", nonNull(facts.model()), nonNull(facts.catalogVersionCode()),
                nonNull(facts.title())));
        for (String keyword : versionKeywords) {
            String word = words(keyword);
            if (!word.isBlank() && text.contains(" " + word.strip() + " ")) {
                reasons.add(SegmentReason.VERSION);
                matched.add(keyword);
                break;
            }
        }
        BigDecimal colones = priceInColones(facts.price(), facts.currency());
        if (priceRuleEnabled && priceThresholdCrc != null && colones != null && colones.compareTo(priceThresholdCrc) >= 0) {
            reasons.add(SegmentReason.PRICE);
        }
        return new Evaluation(reasons, matched.isEmpty() ? null : String.join(", ", matched));
    }

    /** The rules and the manual decision of the backoffice, which always wins. */
    public static Decision decide(Evaluation evaluation, SegmentOverride override) {
        Set<SegmentReason> reasons = evaluation.reasons().isEmpty() ? EnumSet.noneOf(SegmentReason.class)
                : EnumSet.copyOf(evaluation.reasons());
        if (override == SegmentOverride.INCLUDE) {
            reasons.add(SegmentReason.MANUAL);
            return new Decision(true, reasons, evaluation.matched());
        }
        if (override == SegmentOverride.EXCLUDE) {
            return new Decision(false, reasons, evaluation.matched());
        }
        return new Decision(!reasons.isEmpty(), reasons, evaluation.matched());
    }

    BigDecimal priceInColones(BigDecimal price, String currency) {
        if (price == null) {
            return null;
        }
        if ("CRC".equals(currency)) {
            return price;
        }
        if ("USD".equals(currency) && usdCrcRate != null) {
            return price.multiply(usdCrcRate);
        }
        return null;
    }

    static String makeKey(ListingSegmentPort.Facts facts) {
        return facts.catalogMakeCode() != null && !facts.catalogMakeCode().isBlank() ? slug(facts.catalogMakeCode())
                : slug(facts.brand());
    }

    /** Model of the catalog code ({@code MAKE.MODEL}) or of the text the seller wrote. */
    static String modelKey(ListingSegmentPort.Facts facts) {
        String code = facts.catalogModelCode();
        if (code != null && code.indexOf('.') > 0) {
            return slug(code.substring(code.indexOf('.') + 1));
        }
        return slug(facts.model());
    }

    /** Upper case, without accents, words joined by «-»: «Land Rover» and «LAND-ROVER» give the same key. */
    public static String slug(String value) {
        return words(value).strip().replace(' ', '-').toUpperCase(Locale.ROOT);
    }

    /**
     * Lower case words without accents, padded with spaces, so «C200 AMG», «C200-AMG» and «c200amg» are read as words.
     * «A/T» and «M/T» (transmissions) are removed so the keyword «M» does not match them.
     */
    static String words(String value) {
        if (value == null) {
            return " ";
        }
        String plain = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\b[am]\\s*/\\s*t\\b", " ")
                .replaceAll("[^a-z0-9]+", " ")
                .strip();
        return " " + plain + " ";
    }

    /** Cleans a list typed in the backoffice: trimmed, without blanks or repeated entries (case ignored). */
    public static List<String> clean(List<String> values) {
        if (values == null) {
            return List.of();
        }
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            String trimmed = value.strip();
            if (seen.add(trimmed.toUpperCase(Locale.ROOT))) {
                result.add(trimmed);
            }
        }
        return result;
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
    }

    /** @param matched the make, rule or keyword that matched, for the backoffice; null when none */
    public record Evaluation(Set<SegmentReason> reasons, String matched) {
    }

    public record Decision(boolean highEnd, Set<SegmentReason> reasons, String matched) {
    }
}
