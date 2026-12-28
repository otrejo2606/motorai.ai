package ai.motoria.listing.domain;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Automatic moderation of the public questions and answers of a listing. Contact data and payments outside Motoria are
 * the usual start of a scam, so a text that carries a phone, an e-mail, a link, an invitation to talk on another app or
 * a common scam phrase is not published: it waits for the backoffice. Pure and deterministic; false positives (a price
 * written as eight digits) only cost a review, never a lost question.
 */
public final class QuestionModeration {

    /** Why a text was held for review. */
    public enum Reason {
        PHONE,
        EMAIL,
        LINK,
        OFF_PLATFORM,
        SCAM
    }

    /** Costa Rican phones (8 digits starting with 2, 4 to 8, optionally with 506) and long international numbers. */
    private static final Pattern PHONE = Pattern.compile(
            "(?<![\\d₡$])(?:\\+?\\s?506[\\s.-]?)?[245678]\\d{3}[\\s.-]?\\d{4}(?!\\d)"
                    + "|\\+\\d[\\d\\s.-]{9,16}\\d", Pattern.UNICODE_CHARACTER_CLASS);
    /** Digits spelled one by one with separators («8 8 8 8 0 0 0 0»), a usual way around a phone filter. */
    private static final Pattern SPACED_DIGITS = Pattern.compile("(?:\\d[\\s.\\-_/]+){7,}\\d",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern EMAIL = Pattern.compile(
            "[\\p{L}\\d._%+-]+\\s*(?:@|\\(at\\)|\\[at\\]|\\sarroba\\s)\\s*[\\p{L}\\d-]+(?:\\s*(?:\\.|\\spunto\\s|\\sdot\\s)\\s*[a-z]{2,})+",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern LINK = Pattern.compile(
            "(?:https?://|www\\.)\\S+|\\b[\\p{L}\\d-]{2,}\\.(?:com|net|org|cr|co|io|ly|me|app|info|biz|link|site|online|"
                    + "store|shop|xyz|top)\\b(?:/\\S*)?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /** Invitations to leave Motoria (compared without accents and in lower case). */
    private static final List<String> OFF_PLATFORM = List.of("whatsapp", "whatsap", "wasap", "watsap", "wsp", "wpp",
            "telegram", "signal", "messenger", "instagram", "facebook", "tiktok", "llameme", "llamame", "escribame al",
            "escribime", "mi numero", "mi celular", "mi correo", "mi email", "mi telefono");
    /** Common scam phrases in Costa Rica (compared without accents and in lower case). */
    private static final List<String> SCAM = List.of("western union", "moneygram", "money gram", "remesa",
            "pago por adelantado", "pago adelantado", "adelanto para apartar", "deposito de garantia",
            "deposito previo", "deposito para apartar", "transferencia previa", "transfiera antes",
            "sinpe antes", "pague antes", "codigo de verificacion", "codigo de seguridad", "codigo que le llego",
            "codigo que le envie", "tarjeta de regalo", "gift card", "bitcoin", "cripto", "usdt", "estoy fuera del pais",
            "estoy en el extranjero", "se lo envio por courier", "envio el carro", "agente de aduana", "aduanas cobra");

    private QuestionModeration() {
    }

    /** Reasons to hold the text for review, in the order of {@link Reason}; empty when it can be published. */
    public static List<Reason> check(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        text = normalize(text);
        Set<Reason> reasons = EnumSet.noneOf(Reason.class);
        if (PHONE.matcher(text).find() || SPACED_DIGITS.matcher(text).find()) {
            reasons.add(Reason.PHONE);
        }
        if (EMAIL.matcher(text).find()) {
            reasons.add(Reason.EMAIL);
        }
        if (LINK.matcher(text).find()) {
            reasons.add(Reason.LINK);
        }
        String folded = fold(text);
        if (containsWord(folded, OFF_PLATFORM)) {
            reasons.add(Reason.OFF_PLATFORM);
        }
        if (containsWord(folded, SCAM)) {
            reasons.add(Reason.SCAM);
        }
        return new ArrayList<>(reasons);
    }

    /**
     * Compatibility form (NFKC: full-width digits and letters, ligatures and circled characters become the plain ones)
     * without invisible format characters (zero-width spaces and joiners, bidi marks) and with the digits of any script
     * as ASCII digits, so «８８８８ ０００ ０» or
     * «what\u200Bsapp» are read as what they show.
     */
    static String normalize(String text) {
        String compatible = Normalizer.normalize(text, Normalizer.Form.NFKC).replaceAll("\\p{Cf}+", "");
        StringBuilder plain = new StringBuilder(compatible.length());
        compatible.codePoints().forEach(codePoint -> {
            // Decimal digits of any script («٨٨٨٨») count as the ASCII ones.
            if (Character.isDigit(codePoint) && (codePoint < '0' || codePoint > '9')) {
                plain.append((char) ('0' + Character.digit(codePoint, 10)));
            } else {
                plain.appendCodePoint(codePoint);
            }
        });
        return plain.toString();
    }

    static String fold(String text) {
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return decomposed.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static boolean containsWord(String folded, List<String> phrases) {
        String padded = " " + folded + " ";
        for (String phrase : phrases) {
            if (padded.contains(" " + phrase + " ")) {
                return true;
            }
        }
        return false;
    }
}
