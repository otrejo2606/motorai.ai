package ai.motoria.exchangerate.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One load attempt from the BCCR (add-tipo-cambio-bccr), for the «estado de la última carga» of the backoffice.
 * {@code detail} is a short text without credentials (never the URL, the e-mail or the token).
 */
@Entity
@Table(name = "load_run", schema = "fx")
public class LoadRun extends AuditableEntity {

    @Id
    private UUID id;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at", nullable = false)
    private Instant finishedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_kind", nullable = false, length = 10)
    private LoadTrigger trigger;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 10)
    private LoadOutcome outcome;

    @Column(name = "date_from")
    private LocalDate dateFrom;

    @Column(name = "date_to")
    private LocalDate dateTo;

    @Column(name = "days_loaded", nullable = false)
    private int daysLoaded;

    @Column(name = "detail", length = 300)
    private String detail;

    protected LoadRun() {
    }

    public LoadRun(Instant startedAt, Instant finishedAt, LoadTrigger trigger, LoadOutcome outcome, LocalDate dateFrom,
                   LocalDate dateTo, int daysLoaded, String detail) {
        this.id = UUID.randomUUID();
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.trigger = trigger;
        this.outcome = outcome;
        this.dateFrom = dateFrom;
        this.dateTo = dateTo;
        this.daysLoaded = daysLoaded;
        this.detail = detail == null || detail.length() <= 300 ? detail : detail.substring(0, 300);
    }

    public UUID getId() {
        return id;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public LoadTrigger getTrigger() {
        return trigger;
    }

    public LoadOutcome getOutcome() {
        return outcome;
    }

    public LocalDate getDateFrom() {
        return dateFrom;
    }

    public LocalDate getDateTo() {
        return dateTo;
    }

    public int getDaysLoaded() {
        return daysLoaded;
    }

    public String getDetail() {
        return detail;
    }
}
