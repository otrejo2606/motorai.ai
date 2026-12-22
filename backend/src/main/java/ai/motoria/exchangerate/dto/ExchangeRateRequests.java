package ai.motoria.exchangerate.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Requests of the backoffice of the daily exchange rate (add-tipo-cambio-bccr). */
public final class ExchangeRateRequests {

    private ExchangeRateRequests() {
    }

    /** A rate typed by the backoffice when the BCCR is not reachable (source MANUAL). */
    public record ManualRate(@NotNull LocalDate date,
                             @NotNull @DecimalMin("0.0001") @Digits(integer = 8, fraction = 4) BigDecimal buy,
                             @NotNull @DecimalMin("0.0001") @Digits(integer = 8, fraction = 4) BigDecimal sell,
                             @Size(max = 300) String note) {
    }
}
