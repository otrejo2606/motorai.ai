package ai.motoria.financing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.util.UUID;

/** «¿Qué carro me alcanza?» (add-que-carro-me-alcanza): from the budget to the most expensive car. */
public final class AffordabilityViews {

    private AffordabilityViews() {
    }

    /**
     * @param monthlyPayment the installment the buyer can pay, in {@code currency}; null to use the debt capacity of
     *                       the financial profile (signed in with a profile)
     */
    public record AffordabilityRequest(
            @NotNull @Pattern(regexp = "CRC|USD") String currency,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal downPayment,
            @Min(1) @Max(120) int termMonths,
            @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 2) BigDecimal monthlyPayment) {
    }

    /** Where the installment comes from. NONE: no typed installment and no financial profile, nothing computed. */
    public enum Basis {
        PROFILE,
        PAYMENT,
        NONE
    }

    /**
     * Amounts in {@code currency}. The product fields describe the product that finances the most expensive car;
     * all of them are null when no product can finance anything with these values (or with basis NONE).
     *
     * @param maxMonthlyPayment the installment budget: the typed one, or the debt capacity of the profile for the
     *                          chosen product
     * @param monthlyPayment    the installment of {@code loanAmount} with the chosen product
     * @param exchangeRate      colones per dollar used for the conversions (the same as the comparison)
     * @param productCount      products with conditions in force that were considered
     * @param minModelYear      the oldest model year the chosen product finances for this term (its vehicle age
     *                          limit); null without a product or when it has no age limit
     */
    public record AffordabilityView(String currency, BigDecimal downPayment, int termMonths, Basis basis,
                                    boolean signedIn, boolean hasProfile, BigDecimal maxPrice, BigDecimal loanAmount,
                                    BigDecimal maxMonthlyPayment, BigDecimal monthlyPayment, BigDecimal annualRate,
                                    UUID productId, String bankName, String productName, String productCurrency,
                                    BigDecimal exchangeRate, int productCount, Integer minModelYear) {
    }
}
