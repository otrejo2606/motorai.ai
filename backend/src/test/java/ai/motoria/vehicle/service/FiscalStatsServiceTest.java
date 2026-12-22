package ai.motoria.vehicle.service;

import ai.motoria.common.port.CurrencyConversionPort;
import ai.motoria.common.port.FiscalDeviation;
import ai.motoria.common.port.MarketPriceSample;
import ai.motoria.common.port.MarketPriceSamplePort;
import ai.motoria.common.port.MarketPriceSource;
import ai.motoria.vehicle.domain.FiscalValueSource;
import ai.motoria.vehicle.dto.FiscalStatsViews;
import ai.motoria.vehicle.dto.FiscalStatsViews.GroupBy;
import ai.motoria.vehicle.repository.VehicleFiscalValueRepository;
import ai.motoria.vehicle.repository.VehicleFiscalValueRepository.LatestFiscalValue;
import jakarta.enterprise.inject.Instance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pairing of fiscal values with market values and grouping (add-valor-fiscal-estadisticas, D3–D5). Fictitious data.
 */
class FiscalStatsServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    private final VehicleFiscalValueRepository repository = mock(VehicleFiscalValueRepository.class);
    private final List<LatestFiscalValue> fiscalValues = new ArrayList<>();
    private final List<MarketPriceSample> listings = new ArrayList<>();
    private final List<MarketPriceSample> closings = new ArrayList<>();
    private final List<MarketPriceSample> references = new ArrayList<>();
    private FiscalStatsService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        service = new FiscalStatsService();
        service.fiscalValueRepository = repository;
        service.minSamples = 5;
        service.cacheTtl = Duration.ofMinutes(5);
        Instance<MarketPriceSamplePort> ports = mock(Instance.class);
        List<MarketPriceSamplePort> list = List.of(port(MarketPriceSource.LISTING, listings),
                port(MarketPriceSource.CLOSING, closings), port(MarketPriceSource.REFERENCE, references));
        when(ports.iterator()).thenAnswer(invocation -> list.iterator());
        service.samplePorts = ports;
        CurrencyConversionPort conversion = mock(CurrencyConversionPort.class);
        when(conversion.colonesPerDollar()).thenReturn(new BigDecimal("500"));
        when(conversion.toColones(any(), anyString())).thenAnswer(invocation -> {
            BigDecimal amount = invocation.getArgument(0);
            String currency = invocation.getArgument(1);
            return "USD".equals(currency) ? amount.multiply(new BigDecimal("500"))
                    : "CRC".equals(currency) ? amount : null;
        });
        service.currencyConversionPort = conversion;
        when(repository.latestPerVehicle("CR")).thenReturn(fiscalValues);
    }

    @Test
    void publishedPricesAreGroupedWithTheMinimumAndUsdConverted() {
        // Five Toyota Corolla 2019 with fiscal 10 M and prices 9, 10, 12, 14 M and USD 30 000 (15 M).
        String[] prices = {"9000000", "10000000", "12000000", "14000000"};
        for (String price : prices) {
            vehicleWithListing("TOYOTA", "COROLLA", 2019, "SEDAN", "10000000", price, "CRC");
        }
        vehicleWithListing("Toyota", "Corolla", 2019, "SEDAN", "10000000", "30000", "USD");
        // Two Kia Picanto: below the minimum.
        vehicleWithListing("KIA", "PICANTO", 2011, "HATCHBACK", "4000000", "4300000", "CRC");
        vehicleWithListing("KIA", "PICANTO", 2011, "HATCHBACK", "4000000", "4500000", "CRC");
        // An evident outlier: price typed with three zeros too many.
        vehicleWithListing("TOYOTA", "COROLLA", 2019, "SEDAN", "10000000", "12000000000", "CRC");

        FiscalStatsViews.Report report = service.report("CR", MarketPriceSource.LISTING, GroupBy.BRAND_MODEL,
                new FiscalStatsService.Filter(null, null, null, null, null));

        assertEquals(8, report.vehiclesWithFiscalValue());
        assertEquals(8, report.pairs());
        assertEquals(1, report.excluded());
        assertEquals(2, report.groups().size());
        FiscalStatsViews.Group corolla = report.groups().get(0);
        assertEquals("TOYOTA", corolla.brand());
        assertEquals("COROLLA", corolla.model());
        assertTrue(corolla.stats().enoughSamples());
        assertEquals(5, corolla.stats().samples());
        assertEquals(1, corolla.stats().excluded());
        assertEquals(1.2, corolla.stats().medianRatio());
        assertEquals(20.0, corolla.stats().medianDeviationPct());
        assertEquals(1.0, corolla.stats().p25Ratio());
        assertEquals(1.4, corolla.stats().p75Ratio());
        FiscalStatsViews.Group picanto = report.groups().get(1);
        assertFalse(picanto.stats().enoughSamples());
        assertEquals(2, picanto.stats().samples());
        assertNull(picanto.stats().medianRatio());
        assertFalse(report.histogram().isEmpty());
    }

    @Test
    void filtersAndBodyTypeGrouping() {
        for (int i = 0; i < 5; i++) {
            vehicleWithListing("TOYOTA", "RAV4", 2015 + i, "SUV", "10000000", "11000000", "CRC");
        }
        vehicleWithListing("NISSAN", "SENTRA", 2016, "SEDAN", "8000000", "8000000", "CRC");

        FiscalStatsViews.Report report = service.report("CR", MarketPriceSource.LISTING, GroupBy.BODY_TYPE,
                new FiscalStatsService.Filter("toyota", null, 2015, 2019, "suv"));

        assertEquals(5, report.pairs());
        assertEquals(1, report.groups().size());
        assertEquals("SUV", report.groups().get(0).bodyType());
        assertEquals(1.1, report.groups().get(0).stats().medianRatio());

        FiscalStatsViews.Report ranges = service.report("CR", MarketPriceSource.LISTING, GroupBy.YEAR_RANGE,
                new FiscalStatsService.Filter(null, null, null, null, null));
        assertEquals(2015, ranges.groups().get(0).yearFrom());
        assertEquals(2019, ranges.groups().get(0).yearTo());
    }

    @Test
    void closingPricesFindTheVehicleThroughTheListingAndKeepTheMostRecent() {
        UUID vehicle = vehicleWithListing("HONDA", "CIVIC", 2013, "SEDAN", "8000000", "8700000", "CRC");
        UUID listing = listings.get(listings.size() - 1).listingId();
        closings.add(new MarketPriceSample(MarketPriceSource.CLOSING, null, listing, null, null, null, null,
                new BigDecimal("8200000"), "CRC", DAY.minusDays(10)));
        closings.add(new MarketPriceSample(MarketPriceSource.CLOSING, vehicle, listing, null, null, null, null,
                new BigDecimal("8400000"), "CRC", DAY));

        FiscalStatsViews.Report report = service.report("CR", MarketPriceSource.CLOSING, GroupBy.BRAND,
                new FiscalStatsService.Filter(null, null, null, null, null));

        assertEquals(1, report.pairs());
        assertEquals("HONDA", report.groups().get(0).brand());
        assertFalse(report.groups().get(0).stats().enoughSamples());
        assertTrue(report.histogram().isEmpty());
    }

    @Test
    void referencePricesAreMatchedByBrandModelAndYear() {
        for (int i = 0; i < 5; i++) {
            vehicleWithListing("MAZDA", "6", 2013, "SEDAN", "8000000", "9200000", "CRC");
        }
        references.add(new MarketPriceSample(MarketPriceSource.REFERENCE, null, null, "Mazda", "6", 2013, null,
                new BigDecimal("18000"), "USD", DAY));
        references.add(new MarketPriceSample(MarketPriceSource.REFERENCE, null, null, "MAZDA", "6", 2013, null,
                new BigDecimal("8000000"), "CRC", DAY));

        FiscalStatsViews.Report report = service.report("CR", MarketPriceSource.REFERENCE, GroupBy.BRAND_MODEL_YEAR,
                new FiscalStatsService.Filter(null, null, null, null, null));

        // Median of 9 M (USD 18 000) and 8 M = 8.5 M over a fiscal value of 8 M.
        assertEquals(5, report.groups().get(0).stats().samples());
        assertEquals(1.0625, report.groups().get(0).stats().medianRatio());
    }

    @Test
    void expectedDeviationUsesTheNarrowestGroupWithEnoughSamples() {
        for (int i = 0; i < 5; i++) {
            vehicleWithListing("TOYOTA", "HILUX", 2016 + i, "PICKUP", "20000000", "26000000", "CRC");
        }

        Optional<FiscalDeviation> sameYear = service.expectedDeviation("CR", "Toyota", "Hilux", 2016);
        Optional<FiscalDeviation> unknownBrand = service.expectedDeviation("CR", "Lada", "Niva", 1990);

        assertTrue(sameYear.isPresent());
        assertEquals("BRAND_MODEL", sameYear.get().scope());
        assertEquals(MarketPriceSource.LISTING, sameYear.get().marketSource());
        assertEquals(0, new BigDecimal("1.3").compareTo(sameYear.get().medianRatio()));
        assertTrue(unknownBrand.isEmpty());
        // The second and third reads use the pairs in memory.
        verify(repository, times(2)).latestPerVehicle("CR");
    }

    private UUID vehicleWithListing(String brand, String model, int year, String body, String fiscal, String price,
                                    String currency) {
        UUID vehicle = UUID.randomUUID();
        fiscalValues.add(new LatestFiscalValue(vehicle, new BigDecimal(fiscal), FiscalValueSource.CREDID, DAY,
                brand, model, year));
        listings.add(new MarketPriceSample(MarketPriceSource.LISTING, vehicle, UUID.randomUUID(), brand, model, year,
                body, new BigDecimal(price), currency, DAY));
        return vehicle;
    }

    private static MarketPriceSamplePort port(MarketPriceSource source, List<MarketPriceSample> samples) {
        return new MarketPriceSamplePort() {
            @Override
            public MarketPriceSource source() {
                return source;
            }

            @Override
            public List<MarketPriceSample> samples(String countryCode) {
                return samples;
            }
        };
    }
}
