package ai.motoria.vehiclereport.integration;

import java.time.LocalDate;
import java.util.List;

/**
 * What a {@link VinDataProvider} answered for a VIN, already normalized by Motoria (never the raw answer).
 *
 * @param decoded null unless {@code decodeOutcome} is DECODED
 * @param recalls empty unless {@code recallsOutcome} is FOUND
 */
public record VinData(DecodeOutcome decodeOutcome, Decoded decoded, RecallsOutcome recallsOutcome,
                      List<Recall> recalls) {

    public enum DecodeOutcome {
        DECODED,
        /** The provider answered and has nothing usable for this VIN. */
        NO_DATA,
        /** The provider could not answer (timeout, error, unreadable answer). */
        FAILED
    }

    public enum RecallsOutcome {
        /** The provider answered: the list is what it has (it may be empty). */
        FOUND,
        NO_DATA,
        FAILED,
        /** Recalls go by make, model and year: without a decoded model they are not asked. */
        NOT_ASKED
    }

    public VinData {
        recalls = recalls == null ? List.of() : List.copyOf(recalls);
    }

    public static VinData failed() {
        return new VinData(DecodeOutcome.FAILED, null, RecallsOutcome.NOT_ASKED, List.of());
    }

    public static VinData noData() {
        return new VinData(DecodeOutcome.NO_DATA, null, RecallsOutcome.NOT_ASKED, List.of());
    }

    /**
     * Decoded description of the vehicle as built for the United States market. Every value is text as the provider
     * names it (English); null when the provider has no value.
     */
    public record Decoded(String make, String model, Integer modelYear, String manufacturer, String vehicleType,
                          String bodyClass, String trim, String series, String plantCountry, String plantCity,
                          String fuelType, String displacementLiters, String engineCylinders, String engineModel,
                          String transmission, String driveType, String doors, String notes) {

        /** Recalls are published by make, model and model year. */
        public boolean identifiesModel() {
            return make != null && model != null && modelYear != null;
        }
    }

    /**
     * A safety recall campaign.
     *
     * @param campaignNumber identifier of the campaign at the provider (NHTSA campaign number)
     * @param parkIt         the provider advises not to drive the vehicle until it is repaired
     */
    public record Recall(String campaignNumber, LocalDate reportDate, String component, String summary,
                         String consequence, String remedy, String manufacturer, boolean parkIt,
                         boolean parkOutside) {
    }
}
