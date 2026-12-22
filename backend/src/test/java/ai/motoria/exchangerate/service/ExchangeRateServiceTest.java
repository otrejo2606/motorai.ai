package ai.motoria.exchangerate.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.ExchangeRatePort;
import ai.motoria.exchangerate.domain.RateHistory;
import ai.motoria.exchangerate.domain.RateSource;
import ai.motoria.exchangerate.dto.ExchangeRateRequests;
import ai.motoria.exchangerate.dto.ExchangeRateViews;
import ai.motoria.exchangerate.integration.ExchangeRateSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-tipo-cambio-bccr: the rate in force, its fallback, the public view and the manual rate. */
class ExchangeRateServiceTest {

    private ExchangeRateService service;
    private ExchangeRateStore store;
    private ExchangeRateSettings settings;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        store = mock(ExchangeRateStore.class);
        settings = new ExchangeRateSettings();
        service = new ExchangeRateService();
        service.store = store;
        service.settings = settings;
        service.source = mock(ExchangeRateSource.class);
        today = settings.today();
    }

    private static RateHistory.Point point(LocalDate date, String buy, String sell, RateSource source) {
        return new RateHistory.Point(date, new BigDecimal(buy), new BigDecimal(sell), source);
    }

    @Test
    void theRateInForceIsTheSellRateOfTheLastLoadedDay() {
        when(store.history(any(), any())).thenReturn(List.of(
                point(today.minusDays(30), "495.00", "501.00", RateSource.BCCR),
                point(today.minusDays(2), "500.00", "506.40", RateSource.BCCR)));

        ExchangeRatePort.ReferenceRate rate = service.current().orElseThrow();

        assertEquals(today.minusDays(2), rate.date(), "the weekend carries the last rate forward");
        assertEquals(new BigDecimal("506.40"), rate.colonesPerDollar());
        assertEquals("BCCR", rate.source());
        ExchangeRateViews.CurrentRate view = service.publicView();
        assertEquals(new BigDecimal("5.40"), view.variations().get(2).change());
        assertEquals(30, view.series().size());
        assertFalse(view.stale());
    }

    @Test
    void theViewIsCachedUntilALoadInvalidatesIt() {
        when(store.history(any(), any())).thenReturn(List.of(point(today, "500", "506", RateSource.DEMO)));
        service.publicView();
        service.current();
        verify(store, times(1)).history(any(), any());
        service.invalidate();
        service.current();
        verify(store, times(2)).history(any(), any());
    }

    @Test
    void withoutLoadedRatesOrWithTheDatabaseDownEachModuleFallsBackToItsConfiguredRate() {
        when(store.history(any(), any())).thenReturn(List.of());
        assertTrue(service.current().isEmpty());
        assertEquals(new BigDecimal("505.00"), service.colonesPerDollarOr(new BigDecimal("505.00")));
        assertFalse(service.publicView().available());

        service.invalidate();
        when(store.history(any(), any())).thenThrow(new IllegalStateException("database down"));
        assertEquals(new BigDecimal("505.00"), service.colonesPerDollarOr(new BigDecimal("505.00")));
    }

    @Test
    void whenTheDailyRateIsDisabledConversionsKeepTheConfiguredRate() {
        settings.dailyRateEnabled = false;
        assertEquals(Optional.empty(), service.current());
        verify(store, never()).history(any(), any());
    }

    @Test
    void anOldRateIsShownAsStale() {
        when(store.history(any(), any())).thenReturn(List.of(point(today.minusDays(10), "500", "506", RateSource.BCCR)));
        assertTrue(service.publicView().stale());
    }

    @Test
    void aManualRateIsSavedAsManualAndImplausibleValuesAreRefused() {
        ExchangeRateViews.DayRow row = service.registerManual(new ExchangeRateRequests.ManualRate(today,
                new BigDecimal("500.5"), new BigDecimal("507"), "  BCCR caído  "));
        assertEquals("MANUAL", row.source());
        assertEquals("BCCR caído", row.note());
        verify(store).save(eq(List.of(new ExchangeRateSource.DayRate(today, new BigDecimal("500.5000"),
                new BigDecimal("507.0000")))), eq(RateSource.MANUAL), eq("BCCR caído"), any());

        for (ExchangeRateRequests.ManualRate bad : List.of(
                new ExchangeRateRequests.ManualRate(today, new BigDecimal("5050"), new BigDecimal("5060"), null),
                new ExchangeRateRequests.ManualRate(today, new BigDecimal("50.5"), new BigDecimal("507"), null),
                new ExchangeRateRequests.ManualRate(today, new BigDecimal("510"), new BigDecimal("507"), null),
                new ExchangeRateRequests.ManualRate(today.plusDays(2), new BigDecimal("500"), new BigDecimal("507"), null),
                new ExchangeRateRequests.ManualRate(today.minusDays(400), new BigDecimal("500"), new BigDecimal("507"), null))) {
            InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> service.registerManual(bad));
            assertEquals("FX_RATE_INVALID", error.getCode());
        }
        verify(store, times(1)).save(anyList(), any(), any(), any());
    }
}
