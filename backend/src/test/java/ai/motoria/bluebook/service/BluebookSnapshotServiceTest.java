package ai.motoria.bluebook.service;

import ai.motoria.bluebook.domain.MarketSnapshot;
import ai.motoria.bluebook.repository.MarketSnapshotRepository;
import ai.motoria.common.port.ListingBluebookPort;
import ai.motoria.common.port.ListingBluebookPort.Observation;
import ai.motoria.common.port.ListingBluebookPort.Sale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-bluebook: the daily snapshot groups by make, model, year and category in colones, keeps the price trajectory and
 * is idempotent.
 */
class BluebookSnapshotServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 22);

    private final ListingBluebookPort listings = mock(ListingBluebookPort.class);
    private final MarketSnapshotRepository repository = mock(MarketSnapshotRepository.class);
    private BluebookSnapshotService service;

    @BeforeEach
    void setUp() {
        service = new BluebookSnapshotService();
        service.listings = listings;
        service.repository = repository;
        service.currencyConversionPort = BluebookFixtures.currency();
        service.settings = new BluebookSettings();
        when(listings.recordPriceTrajectory("CR", DAY)).thenReturn(3);
    }

    private static Sale sale(int year, long price, String currency, Integer days) {
        return new Sale("HYUNDAI", "HYUNDAI.TUCSON", "Hyundai", "Tucson", year, "CAR", BigDecimal.valueOf(price),
                currency, days);
    }

    private static MarketSnapshot row(List<MarketSnapshot> rows, String modelKey, int year) {
        return rows.stream().filter(row -> row.modelKey().equals(modelKey) && row.modelYear() == year).findFirst()
                .orElseThrow();
    }

    @Test
    void oneRowPerYearAndOneForTheWholeModel() {
        List<Observation> observations = new ArrayList<>(BluebookFixtures.tucsons(2019, 6));
        observations.add(BluebookFixtures.tucson(2020, 24_000, "USD", 60_000));
        observations.add(new Observation("TOYOTA", "TOYOTA.HILUX", "Toyota", "Hilux", null, "CAR",
                new BigDecimal("15000000"), "CRC", 150_000));

        List<MarketSnapshot> rows = service.build("CR", DAY, observations, List.of());

        assertEquals(4, rows.size());
        MarketSnapshot year2019 = row(rows, "HYUNDAI.TUCSON", 2019);
        assertEquals(6, year2019.activeCount());
        assertEquals(6, year2019.pricedCount());
        assertEquals(new BigDecimal("10500000"), year2019.priceMedian());
        assertEquals(new BigDecimal("10500000"), year2019.priceAverage());
        assertEquals(new BigDecimal("10100000"), year2019.priceP10());
        assertEquals(new BigDecimal("10900000"), year2019.priceP90());
        assertEquals(102_500, year2019.mileageMedian());
        assertEquals(0, year2019.usdCount());
        assertNull(year2019.fxRate());
        assertFalse(year2019.demo());

        // The dollar listing is stored in colones, with the rate that was used.
        MarketSnapshot year2020 = row(rows, "HYUNDAI.TUCSON", 2020);
        assertEquals(new BigDecimal("12000000"), year2020.priceMedian());
        assertEquals(1, year2020.usdCount());
        assertEquals(BluebookFixtures.RATE, year2020.fxRate());

        MarketSnapshot model = row(rows, "HYUNDAI.TUCSON", MarketSnapshot.ALL_YEARS);
        assertEquals(7, model.activeCount());
        assertEquals("Hyundai", model.brand());
        assertEquals("Tucson", model.model());
        assertEquals("CAR", model.category());

        // A listing without year only counts in the row of the whole model.
        assertEquals(1, rows.stream().filter(row -> row.modelKey().equals("TOYOTA.HILUX")).count());
        assertEquals(1, row(rows, "TOYOTA.HILUX", MarketSnapshot.ALL_YEARS).activeCount());
    }

    @Test
    void soldListingsGiveTheirClosingPriceAndDaysListed() {
        List<Sale> sales = List.of(sale(2019, 11_000_000, "CRC", 30), sale(2019, 22_000, "USD", 50),
                sale(2019, 10_000_000, "CRC", null), sale(2015, 6_000_000, "CRC", 12));

        List<MarketSnapshot> rows = service.build("CR", DAY, BluebookFixtures.tucsons(2019, 6), sales);

        MarketSnapshot year2019 = row(rows, "HYUNDAI.TUCSON", 2019);
        assertEquals(3, year2019.soldCount());
        assertEquals(new BigDecimal("11000000"), year2019.closingPriceMedian());
        assertEquals(40, year2019.daysListedMedian());
        assertEquals(90, year2019.periodDays());
        assertEquals(BluebookFixtures.RATE, year2019.fxRate());

        // A year with sales but nothing published today still has its row, without price figures.
        MarketSnapshot year2015 = row(rows, "HYUNDAI.TUCSON", 2015);
        assertEquals(0, year2015.activeCount());
        assertNull(year2015.priceMedian());
        assertEquals(1, year2015.soldCount());
        assertEquals(new BigDecimal("6000000"), year2015.closingPriceMedian());
        assertEquals(4, row(rows, "HYUNDAI.TUCSON", MarketSnapshot.ALL_YEARS).soldCount());
    }

    @Test
    void theSnapshotOfADayIsWrittenOnceWithItsPriceTrajectory() {
        when(repository.runExists("CR", DAY)).thenReturn(false);
        when(listings.published("CR", null, null)).thenReturn(BluebookFixtures.tucsons(2019, 6));
        when(listings.soldBetween(eq("CR"), any(), any())).thenReturn(List.of(sale(2019, 11_000_000, "CRC", 30)));

        BluebookSnapshotService.Outcome outcome = service.take(DAY, BluebookSnapshotService.TRIGGER_SCHEDULE, false);

        assertTrue(outcome.taken());
        assertEquals(2, outcome.groups());
        assertEquals(6, outcome.listings());
        assertEquals(1, outcome.sold());
        assertEquals(3, outcome.priceChanges());
        InOrder order = inOrder(repository, listings);
        order.verify(repository).lock("CR", DAY);
        order.verify(repository).runExists("CR", DAY);
        order.verify(listings).recordPriceTrajectory("CR", DAY);
        order.verify(repository).deleteDay("CR", DAY);
        order.verify(repository, times(2)).insert(any());
        order.verify(repository).saveRun("CR", DAY, "SCHEDULE", 2, 6, 1, 3, null);

        // Sold listings of the 90 days that end with the day of the snapshot, in Costa Rica time (UTC-6).
        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);
        verify(listings).soldBetween(eq("CR"), from.capture(), to.capture());
        assertEquals(Instant.parse("2026-09-24T06:00:00Z"), from.getValue());
        assertEquals(Instant.parse("2026-12-23T06:00:00Z"), to.getValue());
    }

    @Test
    void aDayThatAlreadyHasItsSnapshotIsSkipped() {
        when(repository.runExists("CR", DAY)).thenReturn(true);

        BluebookSnapshotService.Outcome outcome = service.take(DAY, BluebookSnapshotService.TRIGGER_CATCH_UP, false);

        assertFalse(outcome.taken());
        verify(repository).lock("CR", DAY);
        verify(listings, never()).recordPriceTrajectory(any(), any());
        verify(listings, never()).published(any(), any(), any());
        verify(repository, never()).deleteDay(any(), any());
        verify(repository, never()).insert(any());
        verify(repository, never()).saveRun(any(), any(), any(), eq(0), eq(0), eq(0), eq(0), any());
    }

    @Test
    void aForcedRunReplacesTheRowsOfTheDayInsteadOfDuplicatingThem() {
        when(repository.runExists("CR", DAY)).thenReturn(true);
        when(listings.published("CR", null, null)).thenReturn(BluebookFixtures.tucsons(2019, 6));
        when(listings.soldBetween(eq("CR"), any(), any())).thenReturn(List.of());

        BluebookSnapshotService.Outcome outcome = service.take(DAY, BluebookSnapshotService.TRIGGER_MANUAL, true);

        assertTrue(outcome.taken());
        InOrder order = inOrder(repository);
        order.verify(repository).deleteDay("CR", DAY);
        order.verify(repository, times(2)).insert(any());
        order.verify(repository).saveRun("CR", DAY, "MANUAL", 2, 6, 0, 3, null);
    }

    @Test
    void theJobNeverFailsAndDoesNothingWhenDisabled() {
        BluebookSnapshotService snapshots = mock(BluebookSnapshotService.class);
        BluebookSnapshotJob job = new BluebookSnapshotJob();
        job.snapshots = snapshots;
        job.settings = new BluebookSettings();
        job.enabled = false;
        job.daily();
        verify(snapshots, never()).take(any(), any(), eq(false));

        job.enabled = true;
        when(snapshots.take(any(), any(), eq(false))).thenThrow(new IllegalStateException("database down"));
        job.catchUp();
        verify(snapshots).take(job.settings.today(), "CATCH_UP", false);
    }
}
