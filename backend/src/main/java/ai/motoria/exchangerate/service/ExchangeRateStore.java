package ai.motoria.exchangerate.service;

import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.exchangerate.domain.DailyRate;
import ai.motoria.exchangerate.domain.LoadRun;
import ai.motoria.exchangerate.domain.RateHistory;
import ai.motoria.exchangerate.domain.RateSource;
import ai.motoria.exchangerate.integration.ExchangeRateSource;
import ai.motoria.exchangerate.repository.DailyRateRepository;
import ai.motoria.exchangerate.repository.LoadRunRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Transactions of the daily rate (add-tipo-cambio-bccr). Short and separate from the call to the BCCR: no database
 * transaction is held open while waiting for the provider.
 */
@ApplicationScoped
public class ExchangeRateStore {

    @Inject
    DailyRateRepository rates;

    @Inject
    LoadRunRepository runs;

    @Transactional
    public Set<LocalDate> storedDates(LocalDate from, LocalDate to) {
        return rates.datesBetween(from, to);
    }

    /** The days in [from, to] plus the last one before {@code from} (so the first days carry it forward). */
    @Transactional
    public List<RateHistory.Point> history(LocalDate from, LocalDate to) {
        List<RateHistory.Point> points = new ArrayList<>();
        rates.latestOnOrBefore(from.minusDays(1)).map(ExchangeRateStore::point).ifPresent(points::add);
        rates.between(from, to).stream().map(ExchangeRateStore::point).forEach(points::add);
        return points;
    }

    /** @return rows inserted or changed */
    @Transactional
    public int save(List<ExchangeRateSource.DayRate> days, RateSource source, String note, Instant now) {
        String actor = AuditSubject.current();
        int changed = 0;
        for (ExchangeRateSource.DayRate day : days) {
            changed += rates.upsert(day.date(), day.buy(), day.sell(), source, note, now, actor);
        }
        return changed;
    }

    @Transactional
    public void record(LoadRun run) {
        runs.persist(run);
    }

    @Transactional
    public List<DailyRate> latest(int size) {
        return rates.latest(size);
    }

    @Transactional
    public List<LoadRun> recentRuns(int size) {
        return runs.recent(size);
    }

    static RateHistory.Point point(DailyRate rate) {
        return new RateHistory.Point(rate.getDate(), rate.getBuy(), rate.getSell(), rate.getSource());
    }
}
