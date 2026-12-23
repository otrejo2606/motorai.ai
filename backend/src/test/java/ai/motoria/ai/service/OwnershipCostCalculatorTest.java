package ai.motoria.ai.service;

import ai.motoria.ai.service.OwnershipCostCalculator.FuelCost;
import ai.motoria.ai.service.OwnershipCostCalculator.FuelPrices;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class OwnershipCostCalculatorTest {

    private static final FuelPrices PRICES = new FuelPrices(15000, "CRC", new BigDecimal("700"),
            new BigDecimal("600"), new BigDecimal("100"), LocalDate.of(2026, 1, 1), "Ejemplo");

    @Test
    void kmPerLiterToLitersPer100Km() {
        assertEquals(new BigDecimal("7.6"), OwnershipCostCalculator.litersPer100Km(new BigDecimal("13.2")));
        assertEquals(new BigDecimal("10.0"), OwnershipCostCalculator.litersPer100Km(new BigDecimal("10")));
        assertEquals(new BigDecimal("5.9"), OwnershipCostCalculator.litersPer100Km(new BigDecimal("17.0")));
        assertNull(OwnershipCostCalculator.litersPer100Km(null));
        assertNull(OwnershipCostCalculator.litersPer100Km(BigDecimal.ZERO));
    }

    @Test
    void monthlyFuelCostFromConsumptionPriceAndYearlyDistance() {
        // 15 000 km / 12.5 km/L = 1 200 L a year; x 700 = 840 000 a year, 70 000 a month.
        FuelCost gasoline = OwnershipCostCalculator.fuelCost("GASOLINE", new BigDecimal("12.5"), null, PRICES);
        assertEquals("GASOLINE", gasoline.fuel());
        assertEquals("LITER", gasoline.unit());
        assertEquals(new BigDecimal("840000"), gasoline.yearly());
        assertEquals(new BigDecimal("70000"), gasoline.monthly());
        assertEquals(15000, gasoline.annualKm());
        assertEquals(new BigDecimal("700"), gasoline.pricePerUnit());
        assertEquals(LocalDate.of(2026, 1, 1), gasoline.priceDate());
        assertEquals("Ejemplo", gasoline.priceSource());

        // A hybrid pays gasoline; a diesel pays diesel.
        assertEquals("GASOLINE", OwnershipCostCalculator.fuelCost("HYBRID", new BigDecimal("17.0"), null, PRICES)
                .fuel());
        // 15 000 / 10 = 1 500 L x 600 = 900 000 a year.
        assertEquals(new BigDecimal("75000"), OwnershipCostCalculator.fuelCost("DIESEL", new BigDecimal("10.0"), null,
                PRICES).monthly());
    }

    @Test
    void anElectricVehiclePaysKilowattHours() {
        // 15 000 km x 18.6 kWh / 100 km = 2 790 kWh x 100 = 279 000 a year, 23 250 a month.
        FuelCost electric = OwnershipCostCalculator.fuelCost("ELECTRIC", null, new BigDecimal("18.6"), PRICES);
        assertEquals("ELECTRICITY", electric.fuel());
        assertEquals("KWH", electric.unit());
        assertEquals(new BigDecimal("279000"), electric.yearly());
        assertEquals(new BigDecimal("23250"), electric.monthly());
    }

    @Test
    void noCostWithoutAPriceAConsumptionOrAFuelThatCanBePriced() {
        FuelPrices none = new FuelPrices(15000, "CRC", null, null, null, null, null);
        assertNull(OwnershipCostCalculator.fuelCost("GASOLINE", new BigDecimal("12.5"), null, none));
        assertNull(OwnershipCostCalculator.fuelCost("GASOLINE", null, null, PRICES));
        assertNull(OwnershipCostCalculator.fuelCost("ELECTRIC", null, null, PRICES));
        assertNull(OwnershipCostCalculator.fuelCost(null, new BigDecimal("12.5"), null, PRICES));
        // It depends on how much it is charged, and LPG has no reference consumption.
        assertNull(OwnershipCostCalculator.fuelCost("PLUG_IN_HYBRID", new BigDecimal("23.0"), new BigDecimal("15.5"),
                PRICES));
        assertNull(OwnershipCostCalculator.fuelCost("LPG", new BigDecimal("9.0"), null, PRICES));
    }
}
