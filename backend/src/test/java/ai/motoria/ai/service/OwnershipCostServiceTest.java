package ai.motoria.ai.service;

import ai.motoria.ai.domain.MaintenancePlan;
import ai.motoria.ai.domain.RunningCost;
import ai.motoria.ai.dto.PricingRequests;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.repository.MaintenancePlanRepository;
import ai.motoria.ai.repository.RunningCostRepository;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.FuelEconomyPort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MaintenancePricePort;
import ai.motoria.common.port.MarketListing;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OwnershipCostServiceTest {

    private static final LocalDate LOADED_ON = LocalDate.of(2026, 3, 1);

    private OwnershipCostService service;
    private MarketListing listing;

    @BeforeEach
    void setUp() {
        service = new OwnershipCostService();
        service.listingMarketPort = mock(ListingMarketPort.class);
        service.runningCostRepository = mock(RunningCostRepository.class);
        service.maintenancePlanRepository = mock(MaintenancePlanRepository.class);
        service.fuelEconomyPort = mock(FuelEconomyPort.class);
        service.maintenancePricePort = mock(MaintenancePricePort.class);
        service.settings = mock(OwnershipCostSettings.class);
        listing = PricingFixtures.listing().brand("Toyota").model("RAV4").year(2019).build();
        when(service.listingMarketPort.findPublished(List.of(listing.id()))).thenReturn(List.of(listing));
        when(service.runningCostRepository.findFor(any(), any(), any(), anyInt())).thenReturn(Optional.empty());
        when(service.maintenancePlanRepository.ofModel(any(), any(), any())).thenReturn(List.of());
        when(service.maintenancePlanRepository.ofSize(any(), any())).thenReturn(List.of());
        when(service.fuelEconomyPort.find(any())).thenReturn(Optional.empty());
        when(service.maintenancePricePort.summarize(any(), any()))
                .thenReturn(new MaintenancePricePort.Summary("SUV", 3, List.of(), 0));
        when(service.settings.prices()).thenReturn(new OwnershipCostCalculator.FuelPrices(15000, "CRC",
                new BigDecimal("700"), new BigDecimal("600"), null, LocalDate.of(2026, 1, 1), "Ejemplo"));
    }

    @Test
    void withoutAnySourceEveryPartIsAbsent() {
        PricingViews.OwnershipCost cost = service.forListing(listing.id());

        assertEquals(listing.id(), cost.listingId());
        assertNull(cost.consumption());
        assertNull(cost.fuelCost());
        assertTrue(cost.maintenance().services().isEmpty());
        assertTrue(cost.maintenance().plan().isEmpty());
        assertNull(cost.maintenance().yearly());
        assertEquals(3, cost.maintenance().minWorkshops());
    }

    @Test
    void theEpaReferenceIsShownWithItsLevelAndTheFuelCostWithItsAssumptions() {
        when(service.fuelEconomyPort.find(any())).thenReturn(Optional.of(new FuelEconomyPort.Reference(
                "NO_TRANSMISSION", true, 2019, 2, new BigDecimal("11.1"), new BigDecimal("14.6"),
                new BigDecimal("12.5"), null, "EPA", "fueleconomy.gov/id/41122")));

        PricingViews.OwnershipCost cost = service.forListing(listing.id());

        PricingViews.Consumption consumption = cost.consumption();
        assertEquals("EPA", consumption.source());
        assertEquals("NO_TRANSMISSION", consumption.matchLevel());
        assertTrue(consumption.approximate());
        assertEquals(2019, consumption.referenceYear());
        assertEquals(new BigDecimal("12.5"), consumption.combinedKml());
        assertEquals(new BigDecimal("9.0"), consumption.cityL100());
        assertEquals(new BigDecimal("6.8"), consumption.highwayL100());
        assertEquals(new BigDecimal("8.0"), consumption.combinedL100());
        assertNull(consumption.sourceName());
        // 15 000 km / 12.5 km/L x 700 / 12.
        assertEquals(new BigDecimal("70000"), cost.fuelCost().monthly());
        assertEquals(15000, cost.fuelCost().annualKm());
        assertEquals(LocalDate.of(2026, 1, 1), cost.fuelCost().priceDate());
        assertEquals("Ejemplo", cost.fuelCost().priceSource());
    }

    @Test
    void theVehicleSentToTheLookupIsTheOneOfTheListing() {
        service.forListing(listing.id());

        verify(service.fuelEconomyPort).find(new FuelEconomyPort.Vehicle("Toyota", "RAV4",
                listing.catalogModelCode(), 2019, listing.engineDisplacementCc(), listing.fuel(),
                listing.transmission(), listing.drivetrain()));
    }

    @Test
    void theRowOfTheAdminWinsOverTheEpa() {
        RunningCost loaded = RunningCost.load("CR", "Toyota", "RAV4", 2018, 2020, new BigDecimal("10.00"),
                new BigDecimal("450000"), "CRC", "Ficha técnica del importador", LOADED_ON, null);
        when(service.runningCostRepository.findFor("CR", "Toyota", "RAV4", 2019)).thenReturn(Optional.of(loaded));
        when(service.fuelEconomyPort.find(any())).thenReturn(Optional.of(new FuelEconomyPort.Reference("EXACT",
                false, 2019, 1, new BigDecimal("11.1"), new BigDecimal("14.6"), new BigDecimal("12.5"), null, "EPA",
                "x")));

        PricingViews.OwnershipCost cost = service.forListing(listing.id());

        assertEquals("ADMIN", cost.consumption().source());
        assertFalse(cost.consumption().approximate());
        assertNull(cost.consumption().matchLevel());
        assertNull(cost.consumption().cityKml());
        assertEquals(new BigDecimal("10.00"), cost.consumption().combinedKml());
        assertEquals(new BigDecimal("10.0"), cost.consumption().combinedL100());
        assertEquals("Ficha técnica del importador", cost.consumption().sourceName());
        assertEquals(LOADED_ON, cost.consumption().sourceDate());
        verify(service.fuelEconomyPort, never()).find(any());
        assertEquals(new BigDecimal("450000"), cost.maintenance().yearly().amount());
        assertEquals("CRC", cost.maintenance().yearly().currency());
    }

    @Test
    void anAdminRowWithOnlyMaintenanceLeavesTheConsumptionToTheEpa() {
        RunningCost loaded = RunningCost.load("CR", "Toyota", "RAV4", 2018, 2020, null, new BigDecimal("450000"),
                "CRC", "Taller de la marca", LOADED_ON, null);
        when(service.runningCostRepository.findFor("CR", "Toyota", "RAV4", 2019)).thenReturn(Optional.of(loaded));
        when(service.fuelEconomyPort.find(any())).thenReturn(Optional.of(new FuelEconomyPort.Reference("EXACT",
                false, 2019, 1, new BigDecimal("11.1"), new BigDecimal("14.6"), new BigDecimal("12.5"), null, "EPA",
                "x")));

        PricingViews.OwnershipCost cost = service.forListing(listing.id());

        assertEquals("EPA", cost.consumption().source());
        assertNotNull(cost.maintenance().yearly());
        // The comparator shows the same consumption as the listing page.
        PricingViews.RunningCostData row = PricingViewMapper.runningCostData(loaded, cost.consumption());
        assertEquals(new BigDecimal("12.5"), row.kmPerLiter());
        assertEquals("EPA", row.consumptionSource());
        assertEquals(new BigDecimal("450000"), row.maintenancePerYear());
        assertNull(PricingViewMapper.runningCostData(null, null));
    }

    @Test
    void noFuelCostWhileThePriceIsNotConfigured() {
        when(service.fuelEconomyPort.find(any())).thenReturn(Optional.of(new FuelEconomyPort.Reference("EXACT",
                false, 2019, 1, new BigDecimal("11.1"), new BigDecimal("14.6"), new BigDecimal("12.5"), null, "EPA",
                "x")));
        when(service.settings.prices()).thenReturn(new OwnershipCostCalculator.FuelPrices(15000, "CRC", null, null,
                null, null, null));

        PricingViews.OwnershipCost cost = service.forListing(listing.id());

        assertNotNull(cost.consumption());
        assertNull(cost.fuelCost());
    }

    @Test
    void workshopPricesAndThePlanOfTheModelBeforeTheOneOfTheSegment() {
        when(service.maintenancePricePort.summarize(listing.bodyType(), listing.seats()))
                .thenReturn(new MaintenancePricePort.Summary("SUV", 2, List.of(new MaintenancePricePort.ServicePrice(
                        "OIL_CHANGE", new BigDecimal("34000"), new BigDecimal("42000"), new BigDecimal("46000"), 3,
                        "CRC")), 1));
        MaintenancePlan oilOfModel = plan("Toyota", "RAV4", null, 2018, 2020, "OIL_CHANGE", "40000");
        MaintenancePlan oilOfOtherYears = plan("Toyota", "RAV4", null, 2006, 2012, "TIMING_BELT", "150000");
        MaintenancePlan oilOfSegment = plan(null, null, "SUV", null, null, "OIL_CHANGE", "38000");
        MaintenancePlan brakesOfSegment = plan(null, null, "SUV", null, null, "BRAKE_PADS", "60000");
        when(service.maintenancePlanRepository.ofModel("CR", "Toyota", "RAV4"))
                .thenReturn(List.of(oilOfModel, oilOfOtherYears));
        when(service.maintenancePlanRepository.ofSize("CR", "SUV")).thenReturn(List.of(oilOfSegment,
                brakesOfSegment));

        PricingViews.Maintenance maintenance = service.forListing(listing.id()).maintenance();

        assertEquals("SUV", maintenance.vehicleSize());
        assertEquals(2, maintenance.minWorkshops());
        assertEquals(1, maintenance.withheld());
        assertEquals("OIL_CHANGE", maintenance.services().get(0).kind());
        assertEquals(new BigDecimal("42000"), maintenance.services().get(0).median());
        assertEquals(3, maintenance.services().get(0).workshops());
        assertEquals(List.of("BRAKE_PADS", "OIL_CHANGE"),
                maintenance.plan().stream().map(PricingViews.MaintenancePlanLine::kind).toList());
        assertEquals("SEGMENT", maintenance.plan().get(0).scope());
        assertEquals("MODEL", maintenance.plan().get(1).scope());
        assertEquals(new BigDecimal("40000"), maintenance.plan().get(1).costMin());
        assertEquals("Manual del propietario", maintenance.plan().get(1).sourceName());
    }

    @Test
    void aListingThatIsNotPublishedIsNotFound() {
        UUID unknown = UUID.randomUUID();
        when(service.listingMarketPort.findPublished(List.of(unknown))).thenReturn(List.of());

        assertThrows(NotFoundException.class, () -> service.forListing(unknown));
    }

    @Test
    void aPlanLineIsOfAModelOrOfASegmentWithAnIntervalAndAnOrderedRange() {
        assertEquals(List.of(), MaintenancePlanService.problems(request("Toyota", "RAV4", null, 2018, 2020, 10000,
                "30000", "45000")));
        assertEquals(List.of(), MaintenancePlanService.problems(request(null, null, "SUV", null, null, 10000,
                "30000", "30000")));
        assertEquals(List.of("scope"), MaintenancePlanService.problems(request("Toyota", "RAV4", "SUV", null, null,
                10000, "30000", "45000")));
        assertEquals(List.of("scope"), MaintenancePlanService.problems(request("Toyota", null, null, null, null,
                10000, "30000", "45000")));
        assertEquals(List.of("scope"), MaintenancePlanService.problems(request(null, " ", null, null, null, 10000,
                "30000", "45000")));
        assertEquals(List.of("yearRange", "interval", "costRange"), MaintenancePlanService.problems(request("Toyota",
                "RAV4", null, 2020, 2018, null, "45000", "30000")));
        assertEquals(List.of("yearRange"), MaintenancePlanService.problems(request("Toyota", "RAV4", null, 2020,
                null, 10000, "30000", "45000")));
    }

    private static PricingRequests.CreateMaintenancePlan request(String brand, String model, String size,
                                                                 Integer yearFrom, Integer yearTo, Integer intervalKm,
                                                                 String costMin, String costMax) {
        return new PricingRequests.CreateMaintenancePlan(null, brand, model, size, yearFrom, yearTo, "OIL_CHANGE",
                intervalKm, null, new BigDecimal(costMin), new BigDecimal(costMax), "CRC", "Manual del propietario",
                LOADED_ON, null);
    }

    private static MaintenancePlan plan(String brand, String model, String size, Integer yearFrom, Integer yearTo,
                                        String kind, String costMin) {
        return MaintenancePlan.load(new MaintenancePlan.Data("CR", brand, model, size, yearFrom, yearTo, kind, 10000,
                6, new BigDecimal(costMin), new BigDecimal(costMin).add(new BigDecimal("10000")), "CRC",
                "Manual del propietario", LOADED_ON, null));
    }
}
