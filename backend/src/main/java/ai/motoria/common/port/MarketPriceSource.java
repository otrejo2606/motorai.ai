package ai.motoria.common.port;

/**
 * "Market value" compared with the fiscal value in the statistics (add-valor-fiscal-estadisticas, D3).
 */
public enum MarketPriceSource {
    /** Price published in the listing (PUBLISHED or SOLD), the most recent listing of each vehicle. */
    LISTING,
    /** Real closing price: final price of an assisted sale or price agreed in the notarial file. The most reliable. */
    CLOSING,
    /** Reference price loaded by an ADMIN for the brand, model and year (ai.reference_price, active and in force). */
    REFERENCE
}
