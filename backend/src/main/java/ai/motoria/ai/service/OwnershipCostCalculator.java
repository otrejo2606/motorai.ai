package ai.motoria.ai.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Arithmetic of «Costo de uso estimado» (add-costo-de-uso): km/L to L/100 km and the fuel cost of a month from a
 * consumption, a price per unit and a yearly distance. Pure, tested by {@code OwnershipCostCalculatorTest}.
 */
public final class OwnershipCostCalculator {

    public static final String UNIT_LITER = "LITER";
    public static final String UNIT_KWH = "KWH";

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal MONTHS = BigDecimal.valueOf(12);

    /**
     * Prices the operator configured; any of them may be null (not configured).
     *
     * @param effectiveDate date the prices are in force since; null when not declared
     */
    public record FuelPrices(int annualKm, String currency, BigDecimal gasoline, BigDecimal diesel,
                             BigDecimal electricityKwh, LocalDate effectiveDate, String source) {
    }

    /**
     * @param fuel         GASOLINE, DIESEL or ELECTRICITY: what is paid for
     * @param unit         LITER or KWH
     * @param monthly      cost of a month, rounded to the unit of the currency
     */
    public record FuelCost(String fuel, BigDecimal pricePerUnit, String unit, String currency, LocalDate priceDate,
                           String priceSource, int annualKm, BigDecimal monthly, BigDecimal yearly) {
    }

    private OwnershipCostCalculator() {
    }

    /** Liters per 100 km with one decimal; null without a positive consumption. */
    public static BigDecimal litersPer100Km(BigDecimal kmPerLiter) {
        if (kmPerLiter == null || kmPerLiter.signum() <= 0) {
            return null;
        }
        return HUNDRED.divide(kmPerLiter, 1, RoundingMode.HALF_UP);
    }

    /**
     * Fuel cost of the vehicle, or null when it cannot be told honestly: no consumption, no configured price for its
     * fuel, a fuel without price (LPG, other) or a plug-in hybrid (it depends on how much it is charged).
     *
     * @param listingFuel   fuel of the listing (GASOLINE, DIESEL, HYBRID, PLUG_IN_HYBRID, ELECTRIC...); null counts as
     *                      unknown
     * @param combinedKml   combined km per liter; null for an electric vehicle
     * @param kwhPer100Km   electricity per 100 km; used only for an electric vehicle
     */
    public static FuelCost fuelCost(String listingFuel, BigDecimal combinedKml, BigDecimal kwhPer100Km,
                                    FuelPrices prices) {
        if (listingFuel == null || prices == null) {
            return null;
        }
        BigDecimal annualKm = BigDecimal.valueOf(prices.annualKm());
        BigDecimal units;
        BigDecimal price;
        String fuel;
        String unit;
        switch (listingFuel) {
            case "GASOLINE", "HYBRID" -> {
                fuel = "GASOLINE";
                unit = UNIT_LITER;
                price = prices.gasoline();
                units = perYear(annualKm, combinedKml);
            }
            case "DIESEL" -> {
                fuel = "DIESEL";
                unit = UNIT_LITER;
                price = prices.diesel();
                units = perYear(annualKm, combinedKml);
            }
            case "ELECTRIC" -> {
                fuel = "ELECTRICITY";
                unit = UNIT_KWH;
                price = prices.electricityKwh();
                units = kwhPer100Km == null || kwhPer100Km.signum() <= 0 ? null
                        : annualKm.multiply(kwhPer100Km).divide(HUNDRED, 4, RoundingMode.HALF_UP);
            }
            default -> {
                return null;
            }
        }
        if (price == null || units == null) {
            return null;
        }
        BigDecimal yearly = units.multiply(price).setScale(0, RoundingMode.HALF_UP);
        BigDecimal monthly = units.multiply(price).divide(MONTHS, 0, RoundingMode.HALF_UP);
        return new FuelCost(fuel, price, unit, prices.currency(), prices.effectiveDate(), prices.source(),
                prices.annualKm(), monthly, yearly);
    }

    private static BigDecimal perYear(BigDecimal annualKm, BigDecimal kmPerLiter) {
        if (kmPerLiter == null || kmPerLiter.signum() <= 0) {
            return null;
        }
        return annualKm.divide(kmPerLiter, 4, RoundingMode.HALF_UP);
    }
}
