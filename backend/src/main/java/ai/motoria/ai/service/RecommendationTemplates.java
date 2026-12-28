package ai.motoria.ai.service;

import ai.motoria.ai.domain.RecommendationReason;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Fixed texts of the buyer assistant in Spanish and English (add-comparador-precio, design D7). Used when the language
 * model is the stub, is not configured, fails or its answer does not pass {@link RecommendationExplanationValidator}.
 * Built only from the reasons decided by the rules, so they never add facts.
 */
public final class RecommendationTemplates {

    private static final Map<RecommendationReason, String> ES = new EnumMap<>(RecommendationReason.class);
    private static final Map<RecommendationReason, String> EN = new EnumMap<>(RecommendationReason.class);

    static {
        put(RecommendationReason.PRICE_BELOW_RANGE, "precio bajo el rango justo estimado",
                "price below the estimated fair range");
        put(RecommendationReason.PRICE_WITHIN_RANGE, "precio dentro del rango justo estimado",
                "price within the estimated fair range");
        put(RecommendationReason.PRICE_ABOVE_RANGE, "precio sobre el rango justo estimado",
                "price above the estimated fair range");
        put(RecommendationReason.NO_FAIR_PRICE, "sin rango de precio justo por falta de datos comparables",
                "no fair price range for lack of comparable data");
        put(RecommendationReason.CERTIFIED, "inspección certificada vigente", "valid certified inspection");
        put(RecommendationReason.NOT_INSPECTED, "sin inspección certificada", "no certified inspection");
        put(RecommendationReason.REGISTRY_VERIFIED, "datos verificados con el Registro Nacional",
                "data verified with the National Registry");
        put(RecommendationReason.NO_DAMAGES_REPORTED, "el peritaje no reporta daños",
                "the inspection reports no damage");
        put(RecommendationReason.DAMAGES_REPORTED, "el peritaje reporta daños moderados o mayores",
                "the inspection reports moderate or worse damage");
        put(RecommendationReason.LOW_MILEAGE, "kilometraje bajo para su año", "low mileage for its year");
        put(RecommendationReason.HIGH_MILEAGE, "kilometraje alto para su año", "high mileage for its year");
        put(RecommendationReason.RECENT_YEAR, "modelo reciente", "recent model year");
        put(RecommendationReason.OLD_YEAR, "modelo con varios años de uso", "older model year");
        put(RecommendationReason.BUDGET_HEADROOM, "deja margen en su presupuesto", "leaves room in your budget");
        put(RecommendationReason.USAGE_MATCH, "se ajusta al uso que indicó", "fits the use you described");
        put(RecommendationReason.USAGE_MISMATCH, "no se ajusta bien al uso que indicó",
                "does not fit the use you described well");
        put(RecommendationReason.EQUIPMENT_MATCH, "tiene equipamiento que usted pidió", "has equipment you asked for");
        put(RecommendationReason.MISSING_FEATURES, "le falta equipamiento que usted pidió",
                "lacks equipment you asked for");
        put(RecommendationReason.FUEL_EFFICIENT, "motorización eficiente (híbrida o eléctrica)",
                "efficient powertrain (hybrid or electric)");
    }

    private RecommendationTemplates() {
    }

    private static void put(RecommendationReason reason, String spanish, String english) {
        ES.put(reason, spanish);
        EN.put(reason, english);
    }

    public static String reason(RecommendationReason reason, String language) {
        return ("en".equals(language) ? EN : ES).get(reason);
    }

    public static String item(RankedRecommendation recommendation, String name, String language) {
        boolean english = "en".equals(language);
        String pros = join(recommendation.pros(), language);
        String cons = join(recommendation.cons(), language);
        StringBuilder text = new StringBuilder();
        text.append(recommendation.rank()).append(". ").append(name).append(". ");
        if (english) {
            text.append(pros.isEmpty() ? "No strong reason in favour." : "In favour: " + pros + ".");
            text.append(cons.isEmpty() ? " Nothing against." : " Against: " + cons + ".");
        } else {
            text.append(pros.isEmpty() ? "Sin razones a favor destacadas." : "A favor: " + pros + ".");
            text.append(cons.isEmpty() ? " Nada en contra." : " En contra: " + cons + ".");
        }
        return text.toString();
    }

    public static String summary(int count, String language) {
        if ("en".equals(language)) {
            return count == 0
                    ? "We found no published listing within your budget and preferences."
                    : "We ranked " + count + " listings with Motoria's rules from your budget, use and preferences."
                    + " No listing moves up for being sponsored.";
        }
        return count == 0
                ? "No encontramos anuncios publicados dentro de su presupuesto y preferencias."
                : "Ordenamos " + count + " anuncios con las reglas de Motoria según su presupuesto, uso y preferencias."
                + " Ningún anuncio sube en el orden por ser patrocinado.";
    }

    private static String join(List<RecommendationReason> reasons, String language) {
        return reasons.stream().map(reason -> reason(reason, language)).collect(Collectors.joining(", "));
    }
}
