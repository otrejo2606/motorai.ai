package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code vehicle} (add-valor-fiscal-estadisticas). The fiscal value is internal: it is never shown to
 * the public nor to the owner; only the notary (in its file) and the aggregated backoffice statistics use it.
 */
public interface VehicleFiscalValuePort {

    /**
     * Stores the fiscal value confirmed by the notary in the terms of a file (colones, day of the confirmation). Does
     * nothing for a missing vehicle or a non positive amount.
     */
    void recordNotaryFiscalValue(UUID vehicleId, BigDecimal amountCrc, LocalDate observedOn, String reference);

    /**
     * Expected market / fiscal relation of vehicles like this one (same brand, model and year; else brand and model;
     * else brand), only when a group reaches the minimum of samples.
     */
    Optional<FiscalDeviation> expectedDeviation(String countryCode, String brand, String model, Integer modelYear);
}
