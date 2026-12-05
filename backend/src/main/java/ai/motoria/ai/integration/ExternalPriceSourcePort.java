package ai.motoria.ai.integration;

import ai.motoria.ai.service.ReferencePoint;

import java.util.List;

/**
 * Port to a future external source of market prices with permission of use (owner gate 3.1 of the roadmap,
 * add-comparador-precio design D3). Not implemented: the only adapter is {@link NoExternalPriceSource}, which returns
 * nothing. A real adapter must declare its source in every point and is combined like the ADMIN reference prices.
 */
public interface ExternalPriceSourcePort {

    /**
     * Prices of the same brand and model for years between {@code yearFrom} and {@code yearTo}, in {@code currency}.
     */
    List<ReferencePoint> lookup(String countryCode, String brand, String model, int yearFrom, int yearTo,
                                String currency);

    String sourceName();
}
