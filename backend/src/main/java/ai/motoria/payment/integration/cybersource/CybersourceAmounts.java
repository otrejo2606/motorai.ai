package ai.motoria.payment.integration.cybersource;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * Amounts as CyberSource expects them: a decimal string in the major unit ("100.00", Secure Acceptance «amount»
 * Amount String (15); REST «orderInformation.amountDetails.totalAmount»). CRC and USD use two decimals (ISO 4217);
 * an amount with more decimals is refused instead of rounded, so Motoria never charges a different amount.
 */
public final class CybersourceAmounts {

    private CybersourceAmounts() {
    }

    public static String format(BigDecimal amount, String currency) {
        String code = currency == null ? "" : currency.toUpperCase(Locale.ROOT);
        if (!"CRC".equals(code) && !"USD".equals(code)) {
            throw new IllegalArgumentException("Unsupported currency " + currency);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("The amount must be positive");
        }
        try {
            return amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("More than two decimals: " + amount, exception);
        }
    }

    /** Reads an amount reported by CyberSource; null when it is missing or not a number. */
    public static BigDecimal parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
