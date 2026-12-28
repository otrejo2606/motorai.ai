package ai.motoria.ai.service;

import ai.motoria.ai.domain.ConfidenceLevel;
import ai.motoria.ai.domain.PriceEstimateStatus;
import ai.motoria.ai.domain.PricePosition;
import ai.motoria.common.port.ListingFairPricePort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-disponibilidad-publica-precio-tarjeta: the verdict of the card is stored after every computation, only with a
 * valid estimate whose confidence is not low, a failure to store it never breaks the fair price, and the job refreshes
 * only the published listings whose verdict is due.
 */
class FairPriceVerdictTest {

    private static final Instant NOW = Instant.parse("2026-12-28T12:00:00Z");

    @Test
    void theCardShowsThePositionOnlyForAValidEstimateWithoutLowConfidence() {
        assertEquals("WITHIN", FairPriceService.verdictPosition(
                PricingFixtures.estimate(PricePosition.WITHIN, ConfidenceLevel.HIGH)));
        assertEquals("BELOW", FairPriceService.verdictPosition(
                PricingFixtures.estimate(PricePosition.BELOW, ConfidenceLevel.MEDIUM)));
        assertEquals("ABOVE", FairPriceService.verdictPosition(
                PricingFixtures.estimate(PricePosition.ABOVE, ConfidenceLevel.HIGH)));
        assertNull(FairPriceService.verdictPosition(
                PricingFixtures.estimate(PricePosition.WITHIN, ConfidenceLevel.LOW)));
        assertNull(FairPriceService.verdictPosition(withStatus(PriceEstimateStatus.LOW_CONFIDENCE)));
        assertNull(FairPriceService.verdictPosition(PricingFixtures.estimate(null, ConfidenceLevel.HIGH)));
        assertNull(FairPriceService.verdictPosition(null));
    }

    @Test
    void theVerdictIsStoredWithThePriceItWasComputedFor() {
        FairPriceService service = new FairPriceService();
        ListingFairPricePort port = mock(ListingFairPricePort.class);
        service.listingFairPricePort = port;
        MarketListing subject = PricingFixtures.listing().price("12500000").build();

        service.recordVerdict(subject, PricingFixtures.estimate(PricePosition.BELOW, ConfidenceLevel.HIGH), NOW);

        ArgumentCaptor<ListingFairPricePort.Verdict> captor = ArgumentCaptor.forClass(ListingFairPricePort.Verdict.class);
        verify(port).saveVerdict(captor.capture());
        ListingFairPricePort.Verdict verdict = captor.getValue();
        assertEquals(subject.id(), verdict.listingId());
        assertEquals("BELOW", verdict.position());
        assertEquals(NOW, verdict.checkedAt());
        assertEquals(0, new BigDecimal("12500000").compareTo(verdict.price()));
        assertEquals("CRC", verdict.currency());
    }

    @Test
    void aLowConfidenceEstimateStoresNoPositionButTheDate() {
        FairPriceService service = new FairPriceService();
        ListingFairPricePort port = mock(ListingFairPricePort.class);
        service.listingFairPricePort = port;
        MarketListing subject = PricingFixtures.listing().build();

        service.recordVerdict(subject, PricingFixtures.estimate(PricePosition.WITHIN, ConfidenceLevel.LOW), NOW);

        ArgumentCaptor<ListingFairPricePort.Verdict> captor = ArgumentCaptor.forClass(ListingFairPricePort.Verdict.class);
        verify(port).saveVerdict(captor.capture());
        assertNull(captor.getValue().position());
        assertEquals(NOW, captor.getValue().checkedAt());
    }

    @Test
    void aFailureToStoreTheVerdictDoesNotBreakTheFairPrice() {
        FairPriceService service = new FairPriceService();
        ListingFairPricePort port = mock(ListingFairPricePort.class);
        when(port.saveVerdict(any())).thenThrow(new IllegalStateException("database down"));
        service.listingFairPricePort = port;
        MarketListing subject = PricingFixtures.listing().build();

        assertDoesNotThrow(() -> service.recordVerdict(subject,
                PricingFixtures.estimate(PricePosition.WITHIN, ConfidenceLevel.HIGH), NOW));
    }

    @Test
    void aListingThatIsNotPublishedAnyMoreIsNotComputed() {
        FairPriceService service = new FairPriceService();
        ListingMarketPort market = mock(ListingMarketPort.class);
        ListingFairPricePort port = mock(ListingFairPricePort.class);
        service.listingMarketPort = market;
        service.listingFairPricePort = port;
        MarketListing sold = PricingFixtures.listing().status(MarketListing.SOLD).build();
        when(market.findListing(sold.id())).thenReturn(Optional.of(sold));
        UUID missing = UUID.randomUUID();
        when(market.findListing(missing)).thenReturn(Optional.empty());

        assertFalse(service.refresh(sold.id()));
        assertFalse(service.refresh(missing));
        verify(port, never()).saveVerdict(any());
    }

    @Test
    void aListingWithoutAPublicPriceIsNotComputed() {
        FairPriceService service = new FairPriceService();
        ListingMarketPort market = mock(ListingMarketPort.class);
        ListingFairPricePort port = mock(ListingFairPricePort.class);
        service.listingMarketPort = market;
        service.listingFairPricePort = port;
        // «Precio a consultar»: the port gives the public price, null.
        MarketListing onRequest = PricingFixtures.listing().price(null).build();
        MarketListing noCurrency = PricingFixtures.listing().currency(null).build();
        when(market.findListing(onRequest.id())).thenReturn(Optional.of(onRequest));
        when(market.findListing(noCurrency.id())).thenReturn(Optional.of(noCurrency));

        assertFalse(service.refresh(onRequest.id()));
        assertFalse(service.refresh(noCurrency.id()));
        verify(market, never()).search(any());
        verify(port, never()).saveVerdict(any());
    }

    @Test
    void theJobRefreshesTheDuePublishedListingsPageByPageAndSkipsFailures() {
        FairPriceVerdictJob job = new FairPriceVerdictJob();
        ListingFairPricePort port = mock(ListingFairPricePort.class);
        FairPriceService service = mock(FairPriceService.class);
        job.listingFairPricePort = port;
        job.fairPriceService = service;
        job.batchSize = 2;
        job.maxPerRun = 500;
        job.maxAge = Duration.ofHours(24);
        UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID third = UUID.fromString("00000000-0000-0000-0000-000000000003");
        Instant cutoff = NOW.minus(Duration.ofHours(24));
        when(port.listingsToRefresh(eq(cutoff), isNull(), eq(2))).thenReturn(List.of(first, second));
        when(port.listingsToRefresh(cutoff, second, 2)).thenReturn(List.of(third));
        when(port.listingsToRefresh(cutoff, third, 2)).thenReturn(List.of());
        when(service.refresh(first)).thenReturn(true);
        when(service.refresh(second)).thenThrow(new IllegalStateException("model failed"));
        when(service.refresh(third)).thenReturn(true);

        FairPriceVerdictJob.RunResult result = job.run(NOW);

        assertEquals(2, result.refreshed());
        assertEquals(1, result.failed());
        verify(service, times(1)).refresh(third);
        verify(port, times(3)).listingsToRefresh(eq(cutoff), any(), eq(2));
    }

    @Test
    void theJobStopsAtTheMostListingsPerRunAndLeavesTheRestForTheNextRun() {
        FairPriceVerdictJob job = new FairPriceVerdictJob();
        ListingFairPricePort port = mock(ListingFairPricePort.class);
        FairPriceService service = mock(FairPriceService.class);
        job.listingFairPricePort = port;
        job.fairPriceService = service;
        job.batchSize = 2;
        job.maxPerRun = 3;
        job.maxAge = Duration.ofHours(24);
        UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID third = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID fourth = UUID.fromString("00000000-0000-0000-0000-000000000004");
        Instant cutoff = NOW.minus(Duration.ofHours(24));
        when(port.listingsToRefresh(eq(cutoff), isNull(), eq(2))).thenReturn(List.of(first, second));
        // Only one listing is left under the cap: the second page asks for one.
        when(port.listingsToRefresh(cutoff, second, 1)).thenReturn(List.of(third));
        when(port.listingsToRefresh(cutoff, third, 2)).thenReturn(List.of(fourth));
        when(service.refresh(any())).thenReturn(true);

        FairPriceVerdictJob.RunResult result = job.run(NOW);

        assertEquals(3, result.refreshed());
        assertEquals(0, result.failed());
        verify(service, never()).refresh(fourth);
        verify(port, never()).listingsToRefresh(eq(cutoff), eq(third), anyInt());
    }

    private static FairPriceEstimate withStatus(PriceEstimateStatus status) {
        return new FairPriceEstimate(status, "CRC", new BigDecimal("10000000"), new BigDecimal("9000000"),
                new BigDecimal("10000000"), new BigDecimal("11000000"), new BigDecimal("0.80"), ConfidenceLevel.HIGH,
                PricePosition.WITHIN, BigDecimal.ZERO, 2, 0, 3, new BigDecimal("0.5"), List.of(), List.of(), List.of());
    }
}
