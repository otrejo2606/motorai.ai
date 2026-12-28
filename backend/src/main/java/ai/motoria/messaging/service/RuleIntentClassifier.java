package ai.motoria.messaging.service;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keyword rules in Spanish (add-whatsapp-asistente, design D7). Accents, case and punctuation are ignored. A tracking
 * code anywhere in the text wins over every other intent (a listing code «MOT-2587» starts the verification of that
 * listing).
 */
@ApplicationScoped
@DefaultBean
public class RuleIntentClassifier implements IntentClassifier {

    static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    /** A listing code (MOT- and only digits, add-plan-maestro-comercial D1) is tried before a partner request. */
    static final Pattern CODE = Pattern.compile("\\b(VER-[" + ALPHABET + "]{5}|MOT-A-[" + ALPHABET + "]{5}|MOT-[0-9]{4,10}"
            + "|MOT-[" + ALPHABET + "]{5})\\b");

    private static final Set<String> YES = Set.of("si", "s", "claro", "de acuerdo", "confirmo", "ok", "okay", "dale",
            "correcto", "acepto", "si confirmo", "si claro", "si esta de acuerdo", "si, confirmo");
    private static final Set<String> NO = Set.of("no", "n", "no gracias", "negativo", "no confirmo");
    private static final Set<String> CANCEL = Set.of("cancelar", "cancela", "cancelo", "salir", "anular", "volver");
    private static final Set<String> OPT_OUT = Set.of("baja", "stop", "detener", "no quiero avisos", "cancelar avisos",
            "darme de baja");
    private static final Set<String> OPT_IN = Set.of("alta", "acepto avisos", "quiero avisos", "si quiero avisos",
            "darme de alta");
    private static final List<String> HUMAN = List.of("persona", "humano", "asesor", "agente", "operador", "alguien",
            "ejecutivo", "hablar con");
    private static final List<String> STATUS = List.of("estado", "como va", "mi solicitud", "mi averia", "mi orden",
            "mi verificacion", "mi caso", "mi reclamo", "seguimiento");
    private static final List<String> PRICES = List.of("precio", "cuanto cuesta", "cuanto vale", "costo", "tarifa",
            "cuanto cobran", "cuanto sale");
    private static final List<String> CHECKS = List.of("que revisan", "que incluye", "que revisa", "que se revisa",
            "que verifican", "que contiene");
    private static final List<String> VERIFY = List.of("verificar", "verificacion", "revisar un carro",
            "revisar el carro", "revisar carro", "quiero solicitar el", "inspeccion");
    private static final List<String> WARRANTY = List.of("garantia");
    private static final List<String> SEAL = List.of("sello", "trust");
    private static final Set<String> GREETING_WORDS = Set.of("hola", "buenas", "buenos", "menu", "inicio", "ayuda",
            "hey", "saludos", "info", "informacion", "opciones");

    @Override
    public Classification classify(String text, boolean menuNumbers) {
        String code = findCode(text);
        if (code != null) {
            return new Classification(Intent.STATUS, code);
        }
        String n = normalize(text);
        if (n.isEmpty()) {
            return new Classification(Intent.UNKNOWN, null);
        }
        if (CANCEL.contains(n)) {
            return of(Intent.CANCEL);
        }
        if (OPT_OUT.contains(n)) {
            return of(Intent.OPT_OUT);
        }
        if (OPT_IN.contains(n)) {
            return of(Intent.OPT_IN);
        }
        if (YES.contains(n)) {
            return of(Intent.YES);
        }
        if (NO.contains(n)) {
            return of(Intent.NO);
        }
        if (menuNumbers && n.matches("^[1-7]$")) {
            return of(switch (n) {
                case "1" -> Intent.VERIFY;
                case "2" -> Intent.STATUS;
                case "3" -> Intent.FAQ_PRICES;
                case "4" -> Intent.FAQ_CHECKS;
                case "5" -> Intent.FAQ_WARRANTY;
                case "6" -> Intent.FAQ_SEAL;
                default -> Intent.HUMAN;
            });
        }
        if (containsAny(n, HUMAN)) {
            return of(Intent.HUMAN);
        }
        if (containsAny(n, STATUS)) {
            return of(Intent.STATUS);
        }
        if (containsAny(n, PRICES)) {
            return of(Intent.FAQ_PRICES);
        }
        if (containsAny(n, CHECKS)) {
            return of(Intent.FAQ_CHECKS);
        }
        if (containsAny(n, VERIFY)) {
            return of(Intent.VERIFY);
        }
        if (containsAny(n, WARRANTY)) {
            return of(Intent.FAQ_WARRANTY);
        }
        if (containsAny(n, SEAL)) {
            return of(Intent.FAQ_SEAL);
        }
        for (String word : n.split(" ")) {
            if (GREETING_WORDS.contains(word)) {
                return of(Intent.GREETING);
            }
        }
        if (n.startsWith("pura vida")) {
            return of(Intent.GREETING);
        }
        return of(Intent.UNKNOWN);
    }

    /** Tracking code in the text (the customer may type it in lower case or with spaces around). */
    static String findCode(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = CODE.matcher(text.toUpperCase(Locale.ROOT));
        return matcher.find() ? matcher.group(1) : null;
    }

    /** Lower case, without accents, punctuation (except the dash) nor repeated spaces. */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9ñ\\- ]+", " ").replaceAll("\\s+", " ").strip();
    }

    private static boolean containsAny(String text, List<String> needles) {
        for (String needle : needles) {
            if (text.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static Classification of(Intent intent) {
        return new Classification(intent, null);
    }
}
