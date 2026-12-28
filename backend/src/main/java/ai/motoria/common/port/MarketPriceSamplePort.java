package ai.motoria.common.port;

import java.util.List;

/**
 * Market prices read by the fiscal value statistics of {@code vehicle} (add-valor-fiscal-estadisticas, D3). Implemented
 * by {@code listing} (published price), {@code assistedsale} and {@code notary} (closing prices) and {@code ai}
 * (reference prices), each on its own schema. Read only.
 */
public interface MarketPriceSamplePort {

    MarketPriceSource source();

    /** Every usable price of the country (positive amount, known currency). */
    List<MarketPriceSample> samples(String countryCode);
}
