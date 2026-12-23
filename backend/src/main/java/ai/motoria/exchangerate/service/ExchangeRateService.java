package ai.motoria.exchangerate.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.ExchangeRatePort;
import ai.motoria.common.signal.ExchangeRateChangedSignal;
import ai.motoria.exchangerate.domain.DailyRate;
import ai.motoria.exchangerate.domain.LoadRun;
import ai.motoria.exchangerate.domain.RateHistory;
import ai.motoria.exchangerate.domain.RateSide;
import ai.motoria.exchangerate.domain.RateSource;
import ai.motoria.exchangerate.dto.ExchangeRateRequests;
import ai.motoria.exchangerate.dto.ExchangeRateViews;
import ai.motoria.exchangerate.exception.ExchangeRateErrorCodes;
import ai.motoria.exchangerate.integration.ExchangeRateSource;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * The daily exchange rate (add-tipo-cambio-bccr): the rate in force for every conversion of the platform
 * ({@link ExchangeRatePort}), the public view with its variations, the backoffice view and the manual rate.
 * <p>
 * The view is kept in memory for {@code motoria.fx.cache-ttl} (5 minutes) and dropped when this instance loads or
 * types a rate. If the database cannot be read the port answers empty, so each module falls back to its configured
 * rate instead of failing the operation.
 */
@ApplicationScoped
public class ExchangeRateService implements ExchangeRatePort {

    static final int SERIES_DAYS = 30;
    static final int[] VARIATION_DAYS = {1, 7, 30};
    /** Seconds an empty answer after a read error is kept, so a database outage is not hit on every conversion. */
    static final long ERROR_RETRY_SECONDS = 60;

    @Inject
    ExchangeRateStore store;

    @Inject
    ExchangeRateSettings settings;

    @Inject
    ExchangeRateSource source;

    @Inject
    Event<ExchangeRateChangedSignal> rateChanged;

    private volatile Cached cached;

    private record Cached(LocalDate today, Instant expiresAt, ExchangeRateViews.CurrentRate view) {
    }

    @Override
    public Optional<ReferenceRate> current() {
        if (!settings.dailyRateEnabled()) {
            return Optional.empty();
        }
        ExchangeRateViews.CurrentRate view = publicView();
        return view.available()
                ? Optional.of(new ReferenceRate(view.date(), view.rate(), view.source()))
                : Optional.empty();
    }

    /** The public view of today (cached). */
    public ExchangeRateViews.CurrentRate publicView() {
        LocalDate today = settings.today();
        Instant now = Instant.now();
        Cached snapshot = cached;
        if (snapshot != null && snapshot.today().equals(today) && now.isBefore(snapshot.expiresAt())) {
            return snapshot.view();
        }
        ExchangeRateViews.CurrentRate view;
        Instant expiresAt = now.plus(settings.cacheTtl());
        try {
            view = view(today, store.history(today.minusDays(SERIES_DAYS), today));
        } catch (RuntimeException exception) {
            Log.warnv("fx.rate.unreadable error={0}", exception.getClass().getSimpleName());
            view = unavailable(today);
            expiresAt = now.plusSeconds(ERROR_RETRY_SECONDS);
        }
        cached = new Cached(today, expiresAt, view);
        return view;
    }

    /**
     * Tells the modules that keep amounts converted with the daily rate (audit finding 5: the normalized price of the
     * listings) that the stored rates changed. Call it after {@link #invalidate()}, once the rates are written.
     */
    public void rateChanged() {
        if (rateChanged != null) {
            rateChanged.fire(new ExchangeRateChangedSignal());
        }
    }

    /** Drops the cached view (after a load or a manual rate in this instance). */
    public void invalidate() {
        cached = null;
    }

    ExchangeRateViews.CurrentRate view(LocalDate today, List<RateHistory.Point> points) {
        RateHistory history = RateHistory.of(points);
        Optional<RateHistory.Point> now = history.on(today);
        if (now.isEmpty()) {
            return unavailable(today);
        }
        RateSide side = settings.referenceSide();
        RateHistory.Point point = now.get();
        List<ExchangeRateViews.Variation> variations = java.util.Arrays.stream(VARIATION_DAYS)
                .mapToObj(days -> history.variation(today, days, side))
                .map(v -> new ExchangeRateViews.Variation(v.days(), v.past(), v.change(), v.percent()))
                .toList();
        List<ExchangeRateViews.SeriesPoint> series = history.series(today, SERIES_DAYS, side).stream()
                .map(p -> new ExchangeRateViews.SeriesPoint(p.date(), p.rate()))
                .toList();
        boolean stale = point.date().isBefore(today.minusDays(settings.staleAfterDays()));
        return new ExchangeRateViews.CurrentRate(true, today, point.date(), point.value(side), side.name(),
                point.buy(), point.sell(), point.source().name(), stale, variations, series);
    }

    private static ExchangeRateViews.CurrentRate unavailable(LocalDate today) {
        return new ExchangeRateViews.CurrentRate(false, today, null, null, null, null, null, null, false, List.of(),
                List.of());
    }

    /** Backoffice: status of the provider, the rate in force, the last loads and the last 90 days. */
    public ExchangeRateViews.AdminStatus adminStatus() {
        invalidate();
        List<LoadRun> runs = store.recentRuns(10);
        List<ExchangeRateViews.LoadRunView> runViews = runs.stream().map(ExchangeRateService::runView).toList();
        List<ExchangeRateViews.DayRow> history = store.latest(settings.backfillDays()).stream()
                .map(ExchangeRateService::dayRow).toList();
        return new ExchangeRateViews.AdminStatus(source.configured(), source.name(), settings.dailyRateEnabled(),
                publicView(), runViews.isEmpty() ? null : runViews.get(0), runViews, history);
    }

    /**
     * A rate typed by the backoffice (source MANUAL) when the BCCR is not reachable. A later BCCR load of the same
     * date replaces it with the official value (design D5).
     */
    public ExchangeRateViews.DayRow registerManual(ExchangeRateRequests.ManualRate request) {
        LocalDate today = settings.today();
        BigDecimal buy = request.buy().setScale(4, RoundingMode.HALF_UP);
        BigDecimal sell = request.sell().setScale(4, RoundingMode.HALF_UP);
        if (request.date().isAfter(today.plusDays(1)) || request.date().isBefore(today.minusDays(365))) {
            throw new InvalidRequestException(ExchangeRateErrorCodes.FX_RATE_INVALID,
                    "The date must be between a year ago and tomorrow");
        }
        if (outOfRange(buy) || outOfRange(sell) || buy.compareTo(sell) > 0) {
            throw new InvalidRequestException(ExchangeRateErrorCodes.FX_RATE_INVALID,
                    "The rates must be plausible and the buy rate cannot be above the sell rate");
        }
        String note = request.note() == null || request.note().isBlank() ? null : request.note().trim();
        Instant now = Instant.now();
        store.save(List.of(new ExchangeRateSource.DayRate(request.date(), buy, sell)), RateSource.MANUAL, note, now);
        invalidate();
        rateChanged();
        Log.infov("fx.rate.manual date={0}", request.date());
        return new ExchangeRateViews.DayRow(request.date(), buy, sell, RateSource.MANUAL.name(), note, now, null);
    }

    private boolean outOfRange(BigDecimal value) {
        return value.compareTo(settings.manualMin()) < 0 || value.compareTo(settings.manualMax()) > 0;
    }

    static ExchangeRateViews.LoadRunView runView(LoadRun run) {
        return new ExchangeRateViews.LoadRunView(run.getId(), run.getStartedAt(), run.getFinishedAt(),
                run.getTrigger().name(), run.getOutcome().name(), run.getDateFrom(), run.getDateTo(),
                run.getDaysLoaded(), run.getDetail());
    }

    static ExchangeRateViews.DayRow dayRow(DailyRate rate) {
        return new ExchangeRateViews.DayRow(rate.getDate(), rate.getBuy(), rate.getSell(), rate.getSource().name(),
                rate.getNote(), rate.getLoadedAt(), rate.getUpdatedBy());
    }
}
