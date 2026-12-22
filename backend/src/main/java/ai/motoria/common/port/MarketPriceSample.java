package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One market price of a vehicle, or of a brand, model and year for reference prices (add-valor-fiscal-estadisticas,
 * D3). No personal data and never the plate.
 *
 * @param vehicleId  vehicle priced; null for a reference price (matched by brand, model and year)
 * @param listingId  listing the price comes from, when there is one (lets a closing without vehicle find it)
 * @param brand      as written in the listing or the reference; null when unknown
 * @param bodyType   code of the listing body type (SUV, SEDAN…); null when unknown
 * @param currency   ISO code (CRC or USD)
 * @param observedOn day of the price (publication, closing, terms or validity start)
 */
public record MarketPriceSample(
        MarketPriceSource source,
        UUID vehicleId,
        UUID listingId,
        String brand,
        String model,
        Integer modelYear,
        String bodyType,
        BigDecimal price,
        String currency,
        LocalDate observedOn) {
}
