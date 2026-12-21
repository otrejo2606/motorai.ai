package ai.motoria.common.port;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Implemented by {@code inspection} (add-mi-garaje): the completed inspections of the listings a seller published for a
 * plate, so «Mi Garaje» can keep the dated report of a car its owner already inspected or certified on Motoria.
 */
public interface InspectionHistoryPort {

    /**
     * @param plateKey plate compared by its key (upper case letters and digits only)
     * @return completed inspections of that seller and plate, latest decision first
     */
    List<CompletedInspection> completedOfSeller(UUID sellerId, String plateKey);

    /**
     * @param finalLevel NOT_CERTIFIED, AI_INSPECTED, PARTNER_INSPECTED or MOTORIA_CERTIFIED
     */
    record CompletedInspection(UUID inspectionId, UUID listingId, String finalLevel, Instant decidedAt) {

        public boolean certified() {
            return finalLevel != null && !"NOT_CERTIFIED".equals(finalLevel);
        }
    }
}
