package ai.motoria.exchangerate.repository;

import ai.motoria.exchangerate.domain.DailyRate;
import ai.motoria.exchangerate.domain.RateSource;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@ApplicationScoped
public class DailyRateRepository implements PanacheRepositoryBase<DailyRate, LocalDate> {

    /** Rates in [from, to], oldest first. */
    public List<DailyRate> between(LocalDate from, LocalDate to) {
        return list("rateDate >= ?1 and rateDate <= ?2 order by rateDate", from, to);
    }

    public Set<LocalDate> datesBetween(LocalDate from, LocalDate to) {
        return new HashSet<>(getEntityManager()
                .createQuery("select r.rateDate from DailyRate r where r.rateDate >= :from and r.rateDate <= :to", LocalDate.class)
                .setParameter("from", from).setParameter("to", to).getResultList());
    }

    /** The last rate on or before {@code day} (gaps and unpublished days carry the previous rate forward). */
    public Optional<DailyRate> latestOnOrBefore(LocalDate day) {
        return find("rateDate <= ?1 order by rateDate desc", day).firstResultOptional();
    }

    /** Newest first, for the backoffice history. */
    public List<DailyRate> latest(int size) {
        return find("order by rateDate desc").page(Page.ofSize(size)).list();
    }

    /**
     * Idempotent upsert by date (concurrent runs or instances write the same row). A row is only rewritten when a value,
     * the source or the note changes, so a repeated load leaves {@code loaded_at} as it was.
     *
     * @return 1 when the row was inserted or changed, 0 when it was already the same
     */
    public int upsert(LocalDate date, BigDecimal buy, BigDecimal sell, RateSource source, String note, Instant now,
                      String actor) {
        return getEntityManager().createNativeQuery("""
                        INSERT INTO fx.daily_rate (rate_date, buy_rate, sell_rate, source, note, loaded_at,
                                                   created_at, created_by, updated_at, updated_by)
                        VALUES (:date, :buy, :sell, :source, :note, :now, :now, :actor, :now, :actor)
                        ON CONFLICT (rate_date) DO UPDATE SET buy_rate = EXCLUDED.buy_rate,
                            sell_rate = EXCLUDED.sell_rate, source = EXCLUDED.source, note = EXCLUDED.note,
                            loaded_at = EXCLUDED.loaded_at, updated_at = EXCLUDED.updated_at,
                            updated_by = EXCLUDED.updated_by
                        WHERE fx.daily_rate.buy_rate <> EXCLUDED.buy_rate
                           OR fx.daily_rate.sell_rate <> EXCLUDED.sell_rate
                           OR fx.daily_rate.source <> EXCLUDED.source
                           OR fx.daily_rate.note IS DISTINCT FROM EXCLUDED.note""")
                .setParameter("date", date)
                .setParameter("buy", buy)
                .setParameter("sell", sell)
                .setParameter("source", source.name())
                .setParameter("note", note)
                .setParameter("now", now)
                .setParameter("actor", actor)
                .executeUpdate();
    }
}
