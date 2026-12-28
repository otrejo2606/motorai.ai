package ai.motoria.promotion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;

/**
 * Spanish labels for the social posts and the share preview (add-promocion-redes). The posts are for Costa Rica, so the
 * texts are in Spanish; codes the map does not know are shown as they come.
 */
final class SocialLabels {

    private static final Map<String, String> PROVINCES = Map.of(
            "SAN_JOSE", "San José", "ALAJUELA", "Alajuela", "CARTAGO", "Cartago", "HEREDIA", "Heredia",
            "GUANACASTE", "Guanacaste", "PUNTARENAS", "Puntarenas", "LIMON", "Limón");

    private static final Map<String, String> TRANSMISSIONS = Map.of(
            "MANUAL", "Manual", "AUTOMATIC", "Automática", "CVT", "Automática CVT",
            "DUAL_CLUTCH", "Doble embrague", "SEMI_AUTOMATIC", "Semiautomática");

    private static final Map<String, String> FUELS = Map.of(
            "GASOLINE", "Gasolina", "DIESEL", "Diésel", "HYBRID", "Híbrido", "PLUG_IN_HYBRID", "Híbrido enchufable",
            "ELECTRIC", "Eléctrico", "LPG", "Gas LP", "OTHER", "Otro combustible");

    private static final Map<String, String> CERTIFICATIONS = Map.of(
            "AI_INSPECTED", "Inspeccionado con IA",
            "PARTNER_INSPECTED", "Revisado por un taller aliado",
            "MOTORIA_CERTIFIED", "Certificado Motoria");

    private SocialLabels() {
    }

    static String province(String code) {
        return code == null ? null : PROVINCES.getOrDefault(code, code);
    }

    static String transmission(String code) {
        return code == null ? null : TRANSMISSIONS.getOrDefault(code, code);
    }

    static String fuel(String code) {
        return code == null ? null : FUELS.getOrDefault(code, code);
    }

    static String certification(String code) {
        return code == null ? null : CERTIFICATIONS.getOrDefault(code, code);
    }

    /** "₡11 450 000" or "$18 500": whole units with a space as thousands separator, as in Costa Rica. */
    static String price(BigDecimal amount, String currency) {
        if (amount == null) {
            return "";
        }
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.ROOT);
        symbols.setGroupingSeparator(' ');
        DecimalFormat format = new DecimalFormat("#,##0", symbols);
        String number = format.format(amount.setScale(0, RoundingMode.HALF_UP));
        String symbol = "USD".equals(currency) ? "$" : "CRC".equals(currency) ? "₡" : currency + " ";
        return symbol + number;
    }

    static String kilometres(Integer mileage) {
        if (mileage == null) {
            return null;
        }
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.ROOT);
        symbols.setGroupingSeparator(' ');
        return new DecimalFormat("#,##0", symbols).format(mileage) + " km";
    }
}
