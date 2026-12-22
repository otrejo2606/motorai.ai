package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code ai} (add-informe-vehiculo): the fair price of a published listing and the running cost loaded
 * for its make, model and year (add-comparador-precio), for the «Informe Motoria». Nothing is estimated here: an empty
 * answer means Motoria has no data.
 */
public interface VehiclePricingPort {

    /** Fair price of a PUBLISHED listing; empty when it is not published or cannot be computed. */
    Optional<FairPrice> fairPrice(UUID listingId);

    Optional<RunningCost> runningCost(String countryCode, String brand, String model, Integer modelYear);

    /**
     * @param status   OK, INSUFFICIENT_DATA or NO_DATA as the fair price model names it
     * @param position where the price of the listing falls (BELOW, FAIR, ABOVE...); null without a range
     */
    record FairPrice(String status, String currency, BigDecimal price, BigDecimal low, BigDecimal center,
                     BigDecimal high, String position, String confidenceLevel, int comparables, String modelVersion,
                     Instant computedAt) {
    }

    /**
     * @param kmPerLiter         consumption; null when not loaded
     * @param maintenancePerYear yearly maintenance; null when not loaded
     */
    record RunningCost(BigDecimal kmPerLiter, BigDecimal maintenancePerYear, String currency, String sourceName,
                       LocalDate sourceDate) {
    }
}
