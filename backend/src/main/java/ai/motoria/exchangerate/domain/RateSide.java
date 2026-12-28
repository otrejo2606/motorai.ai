package ai.motoria.exchangerate.domain;

/**
 * Which BCCR rate converts prices (add-tipo-cambio-bccr, design D2). SELL by default: it is the «tipo de cambio de
 * referencia, venta» banks and the public quote for a buyer who pays in colones for a price in dollars, and the value
 * the press reports as «el tipo de cambio». Configurable with {@code motoria.fx.reference-side}.
 */
public enum RateSide {
    SELL,
    BUY
}
