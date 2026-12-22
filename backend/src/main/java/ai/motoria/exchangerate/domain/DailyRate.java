package ai.motoria.exchangerate.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Colón per dollar rate of one day (add-tipo-cambio-bccr): the BCCR buy (indicator 317) and sell (318) reference
 * rates. One row per date; loads are upserts by date. Written with native SQL by {@code DailyRateRepository}; the
 * entity is for reading.
 */
@Entity
@Table(name = "daily_rate", schema = "fx")
public class DailyRate extends AuditableEntity {

    @Id
    @Column(name = "rate_date", nullable = false)
    private LocalDate rateDate;

    @Column(name = "buy_rate", nullable = false, precision = 12, scale = 4)
    private BigDecimal buy;

    @Column(name = "sell_rate", nullable = false, precision = 12, scale = 4)
    private BigDecimal sell;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 8)
    private RateSource source;

    @Column(name = "note", length = 300)
    private String note;

    @Column(name = "loaded_at", nullable = false)
    private Instant loadedAt;

    protected DailyRate() {
    }

    public DailyRate(LocalDate date, BigDecimal buy, BigDecimal sell, RateSource source, String note, Instant loadedAt) {
        this.rateDate = date;
        this.buy = buy;
        this.sell = sell;
        this.source = source;
        this.note = note;
        this.loadedAt = loadedAt;
    }

    public LocalDate getDate() {
        return rateDate;
    }

    public BigDecimal getBuy() {
        return buy;
    }

    public BigDecimal getSell() {
        return sell;
    }

    public RateSource getSource() {
        return source;
    }

    public String getNote() {
        return note;
    }

    public Instant getLoadedAt() {
        return loadedAt;
    }
}
