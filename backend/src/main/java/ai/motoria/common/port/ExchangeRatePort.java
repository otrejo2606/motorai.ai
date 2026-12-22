package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Implemented by {@code exchangerate} (add-tipo-cambio-bccr): the daily colón per dollar reference rate in force.
 * Callers keep their configured rate as the fallback when no daily rate is loaded (empty), and they freeze the value
 * they used in the operations that store it (assisted sale, commission, settlement line): a new daily rate never
 * recalculates history.
 */
public interface ExchangeRatePort {

    /** The rate in force today (the last loaded rate on or before today), or empty when none is loaded or available. */
    Optional<ReferenceRate> current();

    /** {@code current()} as colones per dollar, or {@code fallback} when there is no daily rate. */
    default BigDecimal colonesPerDollarOr(BigDecimal fallback) {
        return current().map(ReferenceRate::colonesPerDollar).orElse(fallback);
    }

    /**
     * @param date             date of the published rate (it may be before today: weekends and gaps carry it forward)
     * @param colonesPerDollar the reference rate (the BCCR sell rate unless configured otherwise)
     * @param source           BCCR, MANUAL or DEMO
     */
    record ReferenceRate(LocalDate date, BigDecimal colonesPerDollar, String source) {
    }
}
