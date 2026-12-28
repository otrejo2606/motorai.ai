package ai.motoria.coverage.integration;

import ai.motoria.coverage.domain.CostaRicaProvince;
import ai.motoria.coverage.domain.DeductiblePreference;
import ai.motoria.coverage.domain.InsuranceCoverage;
import ai.motoria.coverage.domain.InsuranceQuote;
import ai.motoria.coverage.domain.InsuranceQuoteAdapterKind;
import ai.motoria.coverage.domain.InsuranceQuoteOption;
import ai.motoria.coverage.domain.InsuredVehicleType;
import ai.motoria.coverage.domain.VehicleUse;
import ai.motoria.coverage.service.CoverageSettings;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Demo simulator of the online quote (design D14). Answers at once with two or three options of FICTITIOUS insurers,
 * computed deterministically from the insured value, the vehicle's age, type and use, the policyholder's age and
 * province, the coverages and the deductible: the same data always gives the same premiums. Never real prices.
 * <p>
 * Fixed amounts are defined in colones; a quote in dollars divides them by the simulator's reference exchange rate.
 */
@ApplicationScoped
public class SimulatorInsuranceQuoteAdapter implements InsuranceQuotePort {

    static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");
    static final BigDecimal CIVIL_LIABILITY_CRC = new BigDecimal("95000");
    static final BigDecimal ROADSIDE_CRC = new BigDecimal("19500");
    static final BigDecimal MINIMUM_CRC = new BigDecimal("60000");
    static final BigDecimal OWN_DAMAGE_RATE = new BigDecimal("0.022");
    static final BigDecimal THEFT_RATE = new BigDecimal("0.006");
    /** Splitting the premium in twelve payments costs 5 % more. */
    static final BigDecimal MONTHLY_SURCHARGE = new BigDecimal("1.05");

    @Inject
    CoverageSettings settings;

    /** A fictitious insurer of the demo: price factor, the deductible it applies and its summarized conditions. */
    record DemoInsurer(String name, String product, BigDecimal factor, int deductibleShift, String conditions,
                       boolean motorcycles) {
    }

    static final List<DemoInsurer> INSURERS = List.of(
            new DemoInsurer("Aseguradora Demo A (ficticia)", "Auto Integral Demo", new BigDecimal("1.00"), 0,
                    "Reparación en la red de talleres de la aseguradora. Pago anual o en 12 cuotas con tarjeta.",
                    true),
            new DemoInsurer("Aseguradora Demo B (ficticia)", "Auto Ahorro Demo", new BigDecimal("0.93"), 1,
                    "Prima más baja con deducible un nivel más alto. Reparación solo en talleres convenidos.",
                    true),
            new DemoInsurer("Aseguradora Demo C (ficticia)", "Auto Plus Demo", new BigDecimal("1.09"), 0,
                    "Incluye carro sustituto hasta 7 días tras una colisión cubierta. No aplica a motocicletas.",
                    false));

    @Override
    public InsuranceQuoteAdapterKind kind() {
        return InsuranceQuoteAdapterKind.SIMULATOR;
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public Submission submit(InsuranceQuote quote, Instant now) {
        return new Submission(quote(Input.of(quote), now, settings.quoteValidityDays(),
                settings.quoteSimulatorUsdRate()), "SIM-" + quote.getCode());
    }

    /** Everything the simulator prices on. */
    public record Input(BigDecimal insuredValue, String currency, int vehicleYear, InsuredVehicleType type,
                        VehicleUse use, Set<InsuranceCoverage> coverages, DeductiblePreference deductible,
                        LocalDate holderBirthDate, CostaRicaProvince province) {

        static Input of(InsuranceQuote quote) {
            return new Input(quote.getInsuredValue(), quote.getCurrency(), quote.getVehicleYear(),
                    quote.getVehicleType(), quote.getVehicleUse(), quote.getCoverages(),
                    quote.getDeductiblePreference(), quote.getHolderBirthDate(), quote.getHolderProvince());
        }
    }

    /** Deterministic options for the input at {@code now}. */
    public static List<InsuranceQuoteOption.Data> quote(Input input, Instant now, int validityDays,
                                                        BigDecimal usdRate) {
        LocalDate today = LocalDate.ofInstant(now, ZONE);
        boolean usd = "USD".equals(input.currency());
        Instant validUntil = now.plus(Duration.ofDays(Math.max(1, validityDays)));
        List<InsuranceQuoteOption.Data> options = new ArrayList<>();
        for (DemoInsurer insurer : INSURERS) {
            if (!insurer.motorcycles() && input.type() == InsuredVehicleType.MOTORCYCLE) {
                continue;
            }
            DeductiblePreference deductible = shift(input.deductible(), insurer.deductibleShift());
            BigDecimal annual = annualPremium(input, deductible, today, usd ? usdRate : null)
                    .multiply(insurer.factor());
            annual = round(annual, usd);
            BigDecimal monthly = round(annual.multiply(MONTHLY_SURCHARGE)
                    .divide(BigDecimal.valueOf(12), 6, RoundingMode.HALF_UP), usd);
            options.add(new InsuranceQuoteOption.Data(insurer.name(), insurer.product(), annual, monthly,
                    input.currency(), EnumSet.copyOf(input.coverages()),
                    deductibleText(input.coverages(), deductible, usd ? usdRate : null), insurer.conditions(),
                    validUntil, "SIM-" + options.size()));
        }
        return options;
    }

    /** Annual premium before the insurer's factor, in the quote's currency. */
    private static BigDecimal annualPremium(Input input, DeductiblePreference deductible, LocalDate today,
                                            BigDecimal usdRate) {
        BigDecimal value = input.insuredValue();
        BigDecimal use = useFactor(input.use());
        BigDecimal driver = driverFactor(input.holderBirthDate(), today);
        BigDecimal zone = provinceFactor(input.province());
        BigDecimal total = BigDecimal.ZERO;
        if (input.coverages().contains(InsuranceCoverage.CIVIL_LIABILITY)) {
            total = total.add(fixed(CIVIL_LIABILITY_CRC, usdRate).multiply(use).multiply(driver).multiply(zone));
        }
        if (input.coverages().contains(InsuranceCoverage.OWN_DAMAGE)) {
            total = total.add(value.multiply(OWN_DAMAGE_RATE).multiply(ageFactor(input.vehicleYear(), today))
                    .multiply(damageFactor(input.type())).multiply(use).multiply(driver).multiply(zone)
                    .multiply(deductibleFactor(deductible)));
        }
        if (input.coverages().contains(InsuranceCoverage.THEFT)) {
            total = total.add(value.multiply(THEFT_RATE).multiply(theftFactor(input.type())).multiply(zone)
                    .multiply(deductibleFactor(deductible)));
        }
        if (input.coverages().contains(InsuranceCoverage.ROADSIDE)) {
            total = total.add(fixed(ROADSIDE_CRC, usdRate));
        }
        return total.max(fixed(MINIMUM_CRC, usdRate));
    }

    static BigDecimal fixed(BigDecimal colones, BigDecimal usdRate) {
        return usdRate == null ? colones : colones.divide(usdRate, 6, RoundingMode.HALF_UP);
    }

    /** Colones to the nearest hundred; dollars to the cent. */
    static BigDecimal round(BigDecimal amount, boolean usd) {
        if (usd) {
            return amount.setScale(2, RoundingMode.HALF_UP);
        }
        return amount.divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.UNNECESSARY);
    }

    static BigDecimal useFactor(VehicleUse use) {
        return switch (use) {
            case PRIVATE -> BigDecimal.ONE;
            case PLATFORM -> new BigDecimal("1.25");
            case COMMERCIAL -> new BigDecimal("1.35");
        };
    }

    static BigDecimal ageFactor(int year, LocalDate today) {
        int age = Math.max(0, today.getYear() - year);
        if (age > 10) {
            return new BigDecimal("1.15");
        }
        return age > 5 ? new BigDecimal("1.07") : BigDecimal.ONE;
    }

    static BigDecimal damageFactor(InsuredVehicleType type) {
        return switch (type) {
            case CAR -> BigDecimal.ONE;
            case MOTORCYCLE -> new BigDecimal("1.40");
            case MOTORHOME -> new BigDecimal("1.20");
        };
    }

    static BigDecimal theftFactor(InsuredVehicleType type) {
        return type == InsuredVehicleType.MOTORCYCLE ? new BigDecimal("1.60") : BigDecimal.ONE;
    }

    /** Under 25: 20 % more; 70 or older: 10 % more; unknown birth date: no change. */
    static BigDecimal driverFactor(LocalDate birthDate, LocalDate today) {
        if (birthDate == null) {
            return BigDecimal.ONE;
        }
        int age = Period.between(birthDate, today).getYears();
        if (age < 25) {
            return new BigDecimal("1.20");
        }
        return age >= 70 ? new BigDecimal("1.10") : BigDecimal.ONE;
    }

    static BigDecimal provinceFactor(CostaRicaProvince province) {
        return switch (province) {
            case SAN_JOSE, ALAJUELA, HEREDIA -> new BigDecimal("1.03");
            default -> BigDecimal.ONE;
        };
    }

    static BigDecimal deductibleFactor(DeductiblePreference deductible) {
        return switch (deductible) {
            case LOW -> new BigDecimal("1.12");
            case MEDIUM -> BigDecimal.ONE;
            case HIGH -> new BigDecimal("0.88");
        };
    }

    static DeductiblePreference shift(DeductiblePreference preference, int steps) {
        DeductiblePreference[] values = DeductiblePreference.values();
        return values[Math.min(values.length - 1, preference.ordinal() + steps)];
    }

    /** «15 % de la pérdida, mínimo ₡250 000» (or «mínimo US$495,05»); civil liability alone has no deductible. */
    static String deductibleText(Set<InsuranceCoverage> coverages, DeductiblePreference deductible,
                                 BigDecimal usdRate) {
        if (!coverages.contains(InsuranceCoverage.OWN_DAMAGE) && !coverages.contains(InsuranceCoverage.THEFT)) {
            return "Sin deducible en responsabilidad civil";
        }
        int percent;
        BigDecimal minimum;
        switch (deductible) {
            case LOW -> {
                percent = 10;
                minimum = new BigDecimal("150000");
            }
            case MEDIUM -> {
                percent = 15;
                minimum = new BigDecimal("250000");
            }
            default -> {
                percent = 20;
                minimum = new BigDecimal("400000");
            }
        }
        String amount = usdRate == null ? "₡" + grouped(minimum.setScale(0, RoundingMode.HALF_UP))
                : "US$" + grouped(minimum.divide(usdRate, 0, RoundingMode.HALF_UP));
        return percent + " % de la pérdida, mínimo " + amount;
    }

    private static String grouped(BigDecimal whole) {
        String digits = whole.toPlainString();
        StringBuilder result = new StringBuilder();
        for (int index = 0; index < digits.length(); index++) {
            if (index > 0 && (digits.length() - index) % 3 == 0) {
                result.append(' ');
            }
            result.append(digits.charAt(index));
        }
        return result.toString();
    }
}
