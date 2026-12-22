package ai.motoria.common.port;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code inspection} (add-informe-vehiculo): what Motoria measured of a vehicle in its inspections, for
 * the history of the «Informe Motoria». No photos, no personal data.
 */
public interface VehicleInspectionHistoryPort {

    /** Completed inspections of the vehicle, oldest first (at most 30). */
    List<InspectionRecord> completedByVehicle(UUID vehicleId);

    /** Confirmed odometer readings of the vehicle that were measured (photo read by the AI or typed by the analyst). */
    List<OdometerPoint> measuredOdometer(UUID vehicleId);

    /** The latest TIVE card of DEKRA that Motoria confirmed for the vehicle or one of these listings. */
    Optional<TechnicalReview> latestTechnicalReview(UUID vehicleId, List<UUID> listingIds);

    /**
     * @param finalLevel NOT_CERTIFIED, AI_INSPECTED, PARTNER_INSPECTED or MOTORIA_CERTIFIED
     * @param mode       how it was inspected (AI_ONLY, PARTNER...) as the inspection module names it
     * @param fails      checklist items in FAIL
     * @param attentions checklist items in ATTENTION
     * @param damages    damages confirmed on the bodywork
     */
    record InspectionRecord(UUID inspectionId, UUID listingId, String mode, String finalLevel, Instant decidedAt,
                            int fails, int attentions, int damages, List<String> failedCategories) {

        public InspectionRecord {
            failedCategories = failedCategories == null ? List.of() : List.copyOf(failedCategories);
        }

        public boolean certified() {
            return finalLevel != null && !"NOT_CERTIFIED".equals(finalLevel);
        }
    }

    /** @param source AI_PHOTO or ANALYST */
    record OdometerPoint(UUID inspectionId, int km, String source, Instant observedAt) {
    }

    /**
     * @param outcome FAVORABLE, FAVORABLE_MINOR, UNFAVORABLE or DANGEROUS
     */
    record TechnicalReview(LocalDate inspectionDate, LocalDate validUntil, String outcome, Integer odometerKm,
                           Instant confirmedAt) {
    }
}
