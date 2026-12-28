package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code listing} (add-informe-vehiculo): the listings of a vehicle on Motoria, for the history of the
 * «Informe Motoria». The seller id only travels so the report can decide who is reading; it is never shown.
 */
public interface VehicleListingHistoryPort {

    Optional<ListingRecord> findListing(UUID listingId);

    /** Every listing of the vehicle, oldest first (at most 50). */
    List<ListingRecord> listByVehicle(UUID vehicleId);

    /**
     * Model year and declared mileage of the PUBLISHED and SOLD listings of a country, for the «kilometraje saludable»
     * range of the report (at most 20 000, newest first). No ids: only numbers.
     */
    List<MileageSample> mileageSamples(String countryCode);

    /**
     * @param category     CAR, MOTORCYCLE, TRUCK, VAN, ATV or RV
     * @param bodyType     SUV, SEDAN...; null when not declared
     * @param observedYear year the mileage was declared (publication of the listing)
     */
    record MileageSample(String category, String brand, String model, String bodyType, int modelYear, int mileage,
                         int observedYear) {
    }

    /**
     * @param category          CAR, MOTORCYCLE, TRUCK, VAN, ATV or RV
     * @param bodyType          SUV, SEDAN...; null when not declared
     * @param status            DRAFT, PENDING_REVIEW, PUBLISHED, PAUSED, SOLD, EXPIRED or REJECTED
     * @param publishedAt       first publication; null when it never was public
     * @param previousPrice     price before the last drop; null without a drop
     * @param taxPaid           marchamo declared by the seller; null = not declared
     * @param inspectionCurrent RTV declared by the seller (or verified with a TIVE card); null = not declared
     */
    record ListingRecord(UUID id, String publicCode, UUID sellerId, UUID vehicleId, String countryCode, String status,
                         String category, String bodyType, String brand, String model, Integer modelYear, Integer mileage, BigDecimal price,
                         String currency, BigDecimal previousPrice, Instant priceDroppedAt, Boolean taxPaid,
                         Boolean inspectionCurrent, Integer plateLastDigit, Instant createdAt, Instant publishedAt,
                         Instant soldAt, Instant updatedAt) {

        public boolean published() {
            return "PUBLISHED".equals(status);
        }

        /** It was public at some point: its price and mileage were shown to everyone. */
        public boolean everPublic() {
            return publishedAt != null;
        }
    }
}
