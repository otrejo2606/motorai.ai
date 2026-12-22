package ai.motoria.exchangerate.service;

import ai.motoria.exchangerate.domain.LoadOutcome;
import ai.motoria.exchangerate.domain.LoadRun;
import ai.motoria.exchangerate.domain.LoadTrigger;
import ai.motoria.exchangerate.domain.RateSource;
import ai.motoria.exchangerate.integration.ExchangeRateSource;
import ai.motoria.exchangerate.integration.ExchangeRateSourceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-tipo-cambio-bccr D4: the load without credentials, with a gap, up to date and when the BCCR fails. */
class ExchangeRateLoaderTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);
    private static final Instant NOW = Instant.parse("2026-12-22T12:20:00Z");

    private ExchangeRateLoader loader;
    private ExchangeRateSource source;
    private ExchangeRateStore store;
    private ExchangeRateService service;

    @BeforeEach
    void setUp() {
        source = mock(ExchangeRateSource.class);
        store = mock(ExchangeRateStore.class);
        service = mock(ExchangeRateService.class);
        when(source.name()).thenReturn("BCCR");
        when(source.configured()).thenReturn(true);
        loader = new ExchangeRateLoader();
        loader.source = source;
        loader.store = store;
        loader.service = service;
        loader.settings = new ExchangeRateSettings();
    }

    private static Set<LocalDate> days(LocalDate from, LocalDate to) {
        Set<LocalDate> days = new HashSet<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            days.add(day);
        }
        return days;
    }

    @Test
    void withoutCredentialsTheJobDoesNotCallNorRecord() {
        when(source.configured()).thenReturn(false);
        ExchangeRateLoader.Result result = loader.load(LoadTrigger.SCHEDULE, TODAY, NOW);
        assertEquals(LoadOutcome.SKIPPED, result.outcome());
        verify(source, never()).fetch(any(), any());
        verify(store, never()).record(any());
        verify(store, never()).storedDates(any(), any());
    }

    @Test
    void withoutCredentialsLoadNowRecordsWhyNothingHappened() {
        when(source.configured()).thenReturn(false);
        loader.load(LoadTrigger.MANUAL, TODAY, NOW);
        ArgumentCaptor<LoadRun> run = ArgumentCaptor.forClass(LoadRun.class);
        verify(store).record(run.capture());
        assertEquals(LoadOutcome.SKIPPED, run.getValue().getOutcome());
        verify(source, never()).fetch(any(), any());
    }

    @Test
    void aGapIsAskedInOneRangeAndUpserted() {
        Set<LocalDate> stored = days(TODAY.minusDays(89), TODAY.minusDays(4));
        when(store.storedDates(TODAY.minusDays(89), TODAY.plusDays(1))).thenReturn(stored);
        List<ExchangeRateSource.DayRate> fetched = List.of(
                new ExchangeRateSource.DayRate(TODAY.minusDays(3), new BigDecimal("500"), new BigDecimal("506")),
                new ExchangeRateSource.DayRate(TODAY, new BigDecimal("501"), new BigDecimal("507")));
        when(source.fetch(TODAY.minusDays(3), TODAY.plusDays(1))).thenReturn(fetched);
        when(store.save(eq(fetched), eq(RateSource.BCCR), any(), any())).thenReturn(2);

        ExchangeRateLoader.Result result = loader.load(LoadTrigger.CATCH_UP, TODAY, NOW);

        assertEquals(LoadOutcome.OK, result.outcome());
        assertEquals(2, result.changed());
        verify(service).invalidate();
        ArgumentCaptor<LoadRun> run = ArgumentCaptor.forClass(LoadRun.class);
        verify(store).record(run.capture());
        assertEquals(LoadTrigger.CATCH_UP, run.getValue().getTrigger());
        assertEquals(TODAY.minusDays(3), run.getValue().getDateFrom());
        assertEquals(2, run.getValue().getDaysLoaded());
    }

    @Test
    void upToDateDoesNotCall() {
        when(store.storedDates(any(), any())).thenReturn(days(TODAY.minusDays(89), TODAY.plusDays(1)));
        assertEquals(LoadOutcome.UP_TO_DATE, loader.load(LoadTrigger.SCHEDULE, TODAY, NOW).outcome());
        verify(source, never()).fetch(any(), any());
        verify(store, never()).record(any());
    }

    @Test
    void aFailureIsRecordedAndNothingIsSaved() {
        when(store.storedDates(any(), any())).thenReturn(Set.of());
        when(source.fetch(any(), any())).thenThrow(new ExchangeRateSourceException("The BCCR answered status 500", true));

        ExchangeRateLoader.Result result = loader.load(LoadTrigger.SCHEDULE, TODAY, NOW);

        assertEquals(LoadOutcome.FAILED, result.outcome());
        verify(store, never()).save(anyList(), any(), any(), any());
        ArgumentCaptor<LoadRun> run = ArgumentCaptor.forClass(LoadRun.class);
        verify(store).record(run.capture());
        assertEquals(LoadOutcome.FAILED, run.getValue().getOutcome());
        assertEquals("The BCCR answered status 500", run.getValue().getDetail());
    }

    @Test
    void anEmptyAnswerIsRecorded() {
        when(store.storedDates(any(), any())).thenReturn(Set.of());
        when(source.fetch(any(), any())).thenReturn(List.of());
        ExchangeRateLoader.Result result = loader.load(LoadTrigger.SCHEDULE, TODAY, NOW);
        assertEquals(LoadOutcome.EMPTY, result.outcome());
        verify(store, never()).save(anyList(), any(), any(), any());
    }

    @Test
    void theJobSkipsWhenDisabledAndSurvivesADatabaseError() {
        ExchangeRateJob job = new ExchangeRateJob();
        job.loader = mock(ExchangeRateLoader.class);
        job.settings = new ExchangeRateSettings();
        job.enabled = false;
        job.run(LoadTrigger.SCHEDULE);
        verify(job.loader, never()).load(any(), any(), any());

        job.enabled = true;
        when(job.loader.load(any(), any(), any())).thenThrow(new IllegalStateException("database down"));
        job.run(LoadTrigger.CATCH_UP);
        verify(job.loader).load(eq(LoadTrigger.CATCH_UP), any(), any());
    }
}
