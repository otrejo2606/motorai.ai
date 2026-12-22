package ai.motoria.exchangerate.integration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Port of the official rate provider (add-tipo-cambio-bccr, design D1). Today {@link BccrIndicatorsClient} (classic
 * web service of the BCCR economic indicators); the BCCR renewed its site in November 2025, so a new version of the
 * service only needs another implementation of this interface, without touching the job, the storage or the views.
 */
public interface ExchangeRateSource {

    /** Stored as the source of the rates it returns. */
    String name();

    /** Credentials present and the service enabled: without them the job does not call and records SKIPPED. */
    boolean configured();

    /**
     * Buy and sell rates of each published day in [from, to] (days the provider has not published are absent).
     *
     * @throws ExchangeRateSourceException when the call or the answer fails after the retries
     */
    List<DayRate> fetch(LocalDate from, LocalDate to);

    record DayRate(LocalDate date, BigDecimal buy, BigDecimal sell) {
    }
}
