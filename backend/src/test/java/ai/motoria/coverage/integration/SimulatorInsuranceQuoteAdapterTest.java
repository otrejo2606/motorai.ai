package ai.motoria.coverage.integration;

import ai.motoria.coverage.domain.CostaRicaProvince;
import ai.motoria.coverage.domain.DeductiblePreference;
import ai.motoria.coverage.domain.InsuranceCoverage;
import ai.motoria.coverage.domain.InsuranceQuoteOption;
import ai.motoria.coverage.domain.InsuredVehicleType;
import ai.motoria.coverage.domain.VehicleUse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-respaldo-aliados D14: the demo simulator is deterministic and only names fictitious insurers. */
class SimulatorInsuranceQuoteAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-21T15:00:00Z");
    private static final BigDecimal RATE = new BigDecimal("505");
    private static final Set<InsuranceCoverage> ALL = EnumSet.allOf(InsuranceCoverage.class);

    private static SimulatorInsuranceQuoteAdapter.Input input(BigDecimal value, String currency, InsuredVehicleType type,
                                                              VehicleUse use, Set<InsuranceCoverage> coverages,
                                                              DeductiblePreference deductible, LocalDate birth) {
        return new SimulatorInsuranceQuoteAdapter.Input(value, currency, 2019, type, use, coverages, deductible, birth,
                CostaRicaProvince.CARTAGO);
    }

    private static List<InsuranceQuoteOption.Data> car(VehicleUse use, DeductiblePreference deductible) {
        return SimulatorInsuranceQuoteAdapter.quote(input(new BigDecimal("10000000"), "CRC", InsuredVehicleType.CAR, use,
                ALL, deductible, LocalDate.of(1990, 5, 4)), NOW, 15, RATE);
    }

    @Test
    void aCarGetsThreeFictitiousOptionsWithKnownPremiums() {
        List<InsuranceQuoteOption.Data> options = car(VehicleUse.PRIVATE, DeductiblePreference.MEDIUM);

        assertEquals(3, options.size());
        assertTrue(options.stream().allMatch(option -> option.insurerName().endsWith("(ficticia)")));
        // 95 000 RC + 10 M × 2,2 % × 1,07 (7 years) + 10 M × 0,6 % + 19 500 assistance = 409 900
        assertEquals(new BigDecimal("409900.00"), options.get(0).annualPremium());
        assertEquals(new BigDecimal("35900.00"), options.get(0).monthlyPremium());
        assertEquals("15 % de la pérdida, mínimo ₡250 000", options.get(0).deductible());
        // B: one deductible level higher (0,88 on damage and theft) and 7 % cheaper
        assertEquals(new BigDecimal("348200.00"), options.get(1).annualPremium());
        assertEquals(new BigDecimal("30500.00"), options.get(1).monthlyPremium());
        assertEquals("20 % de la pérdida, mínimo ₡400 000", options.get(1).deductible());
        assertEquals(new BigDecimal("446800.00"), options.get(2).annualPremium());
        assertEquals(new BigDecimal("39100.00"), options.get(2).monthlyPremium());
        assertTrue(options.stream().allMatch(option -> option.validUntil().equals(NOW.plus(Duration.ofDays(15)))));
        assertTrue(options.stream().allMatch(option -> "CRC".equals(option.currency())));
    }

    @Test
    void theSameDataAlwaysGivesTheSamePremiums() {
        assertEquals(car(VehicleUse.PRIVATE, DeductiblePreference.LOW), car(VehicleUse.PRIVATE, DeductiblePreference.LOW));
    }

    @Test
    void premiumsFollowUseDeductibleAndDriverAge() {
        BigDecimal privateUse = car(VehicleUse.PRIVATE, DeductiblePreference.MEDIUM).get(0).annualPremium();
        BigDecimal platform = car(VehicleUse.PLATFORM, DeductiblePreference.MEDIUM).get(0).annualPremium();
        BigDecimal commercial = car(VehicleUse.COMMERCIAL, DeductiblePreference.MEDIUM).get(0).annualPremium();
        assertTrue(platform.compareTo(privateUse) > 0 && commercial.compareTo(platform) > 0);

        BigDecimal low = car(VehicleUse.PRIVATE, DeductiblePreference.LOW).get(0).annualPremium();
        BigDecimal high = car(VehicleUse.PRIVATE, DeductiblePreference.HIGH).get(0).annualPremium();
        assertTrue(low.compareTo(privateUse) > 0 && high.compareTo(privateUse) < 0);

        BigDecimal young = SimulatorInsuranceQuoteAdapter.quote(input(new BigDecimal("10000000"), "CRC",
                InsuredVehicleType.CAR, VehicleUse.PRIVATE, ALL, DeductiblePreference.MEDIUM,
                LocalDate.of(2004, 1, 1)), NOW, 15, RATE).get(0).annualPremium();
        assertTrue(young.compareTo(privateUse) > 0);
    }

    @Test
    void aMotorcycleGetsTwoOptions() {
        List<InsuranceQuoteOption.Data> options = SimulatorInsuranceQuoteAdapter.quote(input(new BigDecimal("3000000"),
                "CRC", InsuredVehicleType.MOTORCYCLE, VehicleUse.PRIVATE, ALL, DeductiblePreference.MEDIUM, null),
                NOW, 15, RATE);
        assertEquals(2, options.size());
    }

    @Test
    void dollarsDivideTheFixedAmountsByTheReferenceRate() {
        List<InsuranceQuoteOption.Data> options = SimulatorInsuranceQuoteAdapter.quote(input(new BigDecimal("20000"),
                "USD", InsuredVehicleType.CAR, VehicleUse.PRIVATE, EnumSet.of(InsuranceCoverage.CIVIL_LIABILITY),
                DeductiblePreference.MEDIUM, LocalDate.of(1990, 5, 4)), NOW, 15, RATE);
        // RC alone: 95 000 / 505 = 188,12; the minimum premium is 60 000 / 505 = 118,81
        assertEquals(new BigDecimal("188.12"), options.get(0).annualPremium());
        assertEquals("USD", options.get(0).currency());
        assertEquals("Sin deducible en responsabilidad civil", options.get(0).deductible());
    }
}
