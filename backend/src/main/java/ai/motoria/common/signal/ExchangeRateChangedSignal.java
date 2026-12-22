package ai.motoria.common.signal;

/**
 * In-process CDI event fired by {@code exchangerate} after a load or a manual rate changed the stored daily rates
 * (audit finding 5). Fired once the rates are written; observers must never fail the load (they catch their own
 * errors). Other instances do not get it: whatever depends on the rate also has a periodic catch-up.
 */
public record ExchangeRateChangedSignal() {
}
