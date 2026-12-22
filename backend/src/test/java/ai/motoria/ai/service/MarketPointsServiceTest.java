package ai.motoria.ai.service;

import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.CurrencyConversionPort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.MarketQuery;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-informe-vehiculo: the «Comparación de precios» only gives anonymous points, in colones, and nothing below the
 * minimum sample.
 */
class MarketPointsServiceTest {

    private static final BigDecimal RATE = new BigDecimal("510");

    private final ListingMarketPort market = mock(ListingMarketPort.class);
    private final CurrencyConversionPort currency = mock(CurrencyConversionPort.class);
    private MarketPointsService service;
    private MarketListing subject;

    @BeforeEach
    void setUp() {
        service = new MarketPointsService();
        service.listingMarketPort = market;
        service.currencyConversionPort = currency;
        when(currency.colonesPerDollar()).thenReturn(RATE);
        when(currency.toColones(any(), any())).thenAnswer(invocation -> {
            BigDecimal amount = invocation.getArgument(0);
            return "USD".equals(invocation.getArgument(1)) ? amount.multiply(RATE) : null;
        });
        subject = PricingFixtures.listing().brand("Hyundai").model("Tucson").year(2019).mileage(96000)
                .price("11500000").build();
        when(market.findListing(subject.id())).thenReturn(Optional.of(subject));
    }

    private List<MarketListing> comparables(int count) {
        List<MarketListing> list = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            list.add(PricingFixtures.listing().brand("Hyundai").model("Tucson").year(2017 + index % 5)
                    .mileage(60000 + index * 7000).price(String.valueOf(12000000 - index * 150000)).build());
        }
        return list;
    }

    @Test
    void pointsCarryOnlyPriceYearAndMileage() throws Exception {
        List<MarketListing> found = comparables(8);
        when(market.search(any())).thenReturn(found);

        PricingViews.MarketPoints points = service.points(subject.id());

        assertEquals("OK", points.status());
        assertEquals("CRC", points.currency());
        assertEquals(8, points.count());
        assertEquals(8, points.points().size());
        assertEquals(0, points.converted());
        assertNull(points.exchangeRate());
        assertEquals(0, new BigDecimal("11500000").compareTo(points.subject().price()));
        assertEquals(2016, points.yearFrom());
        assertEquals(2022, points.yearTo());
        // Sorted by price: the order of the points says nothing about the listings.
        for (int index = 1; index < points.points().size(); index++) {
            assertTrue(points.points().get(index).price().compareTo(points.points().get(index - 1).price()) >= 0);
        }
        // Nothing identifies a listing, a vehicle nor a seller.
        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(points);
        for (MarketListing listing : found) {
            assertFalse(json.contains(listing.id().toString()));
        }
        assertFalse(json.contains(subject.id().toString()));
        for (String field : List.of("\"id\"", "listingId", "seller", "plate", "province", "title", "publicCode")) {
            assertFalse(json.contains(field), field);
        }
        assertEquals(List.of("converted", "mileage", "modelYear", "price"),
                PricingViews.MarketPoint.class.getRecordComponents().length == 4
                        ? java.util.Arrays.stream(PricingViews.MarketPoint.class.getRecordComponents())
                                .map(java.lang.reflect.RecordComponent::getName).sorted().toList()
                        : List.of());
    }

    @Test
    void theSearchIsTheSameMakeAndModelInCloseYearsOfPublishedListingsInAnyCurrency() {
        when(market.search(any())).thenReturn(comparables(6));
        service.points(subject.id());
        ArgumentCaptor<MarketQuery> query = ArgumentCaptor.forClass(MarketQuery.class);
        verify(market).search(query.capture());
        assertEquals("Hyundai", query.getValue().brand());
        assertEquals("Tucson", query.getValue().model());
        assertEquals(2016, query.getValue().yearFrom());
        assertEquals(2022, query.getValue().yearTo());
        assertNull(query.getValue().currency());
        assertFalse(query.getValue().includeSold());
        assertEquals(subject.id(), query.getValue().excludeId());
        assertEquals(150, query.getValue().limit());
    }

    @Test
    void belowTheMinimumSampleNothingIsDrawnAndTheCountIsSaid() {
        when(market.search(any())).thenReturn(comparables(4));
        PricingViews.MarketPoints points = service.points(subject.id());
        assertEquals("INSUFFICIENT_DATA", points.status());
        assertEquals(4, points.count());
        assertEquals(5, points.minSample());
        assertTrue(points.points().isEmpty());

        service.minSample = 4;
        assertEquals("OK", service.points(subject.id()).status());
    }

    @Test
    void dollarListingsAreConvertedToColonesAndTheRateIsReported() {
        List<MarketListing> found = new ArrayList<>(comparables(5));
        found.add(PricingFixtures.listing().brand("Hyundai").model("Tucson").year(2020).mileage(50000)
                .price("24000").currency("USD").build());
        found.add(PricingFixtures.listing().brand("Hyundai").model("Tucson").year(2020).mileage(50000)
                .price("9000").currency("EUR").build());
        found.add(PricingFixtures.listing().brand("Hyundai").model("Tucson").year(2020).price(null).build());
        when(market.search(any())).thenReturn(found);

        PricingViews.MarketPoints points = service.points(subject.id());

        // The listing in a currency without rate and the one without price are left out.
        assertEquals(6, points.count());
        assertEquals(1, points.converted());
        assertEquals(RATE, points.exchangeRate());
        PricingViews.MarketPoint converted = points.points().stream().filter(PricingViews.MarketPoint::converted)
                .findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("12240000").compareTo(converted.price()));
        assertFalse(points.subject().converted());
    }

    @Test
    void aSubjectInDollarsIsAlsoShownInColones() {
        subject = PricingFixtures.listing().brand("Hyundai").model("Tucson").year(2019).price("20000")
                .currency("USD").build();
        when(market.findListing(subject.id())).thenReturn(Optional.of(subject));
        when(market.search(any())).thenReturn(comparables(5));
        PricingViews.MarketPoints points = service.points(subject.id());
        assertEquals(0, new BigDecimal("10200000").compareTo(points.subject().price()));
        assertTrue(points.subject().converted());
        assertEquals(RATE, points.exchangeRate());
        assertEquals(0, points.converted());
    }

    @Test
    void thePointCapIsRespected() {
        service.maxPoints = 10;
        when(market.search(any())).thenReturn(comparables(25));
        PricingViews.MarketPoints points = service.points(subject.id());
        assertEquals(10, points.points().size());
        ArgumentCaptor<MarketQuery> query = ArgumentCaptor.forClass(MarketQuery.class);
        verify(market).search(query.capture());
        assertEquals(10, query.getValue().limit());
    }

    @Test
    void aListingThatIsNotPublishedHasNoComparison() {
        MarketListing sold = PricingFixtures.listing().status(MarketListing.SOLD).build();
        when(market.findListing(sold.id())).thenReturn(Optional.of(sold));
        UUID unknown = UUID.randomUUID();
        when(market.findListing(unknown)).thenReturn(Optional.empty());
        for (UUID id : List.of(sold.id(), unknown)) {
            NotFoundException exception = assertThrows(NotFoundException.class, () -> service.points(id));
            assertEquals(AiErrorCodes.PRICING_LISTING_NOT_FOUND, exception.getCode());
        }
        verify(market, never()).search(any());
    }
}
