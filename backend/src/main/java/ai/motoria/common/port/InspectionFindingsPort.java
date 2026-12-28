package ai.motoria.common.port;

import java.util.List;
import java.util.UUID;

/**
 * Implemented by {@code inspection} (add-respaldo-aliados, design D4): the mechanical failures the last completed
 * inspection recorded (checklist items in FAIL or ATTENTION, for example a leak). They decide whether a warranty needs
 * the provider's written decision and whether a claim is preexisting.
 */
public interface InspectionFindingsPort {

    List<MechanicalFinding> forListing(UUID listingId);

    List<MechanicalFinding> forInspection(UUID inspectionId);

    /**
     * @param category checklist category (ENGINE, TRANSMISSION, BRAKES, ...)
     * @param outcome  FAIL or ATTENTION
     */
    record MechanicalFinding(String category, String item, String outcome) {
    }
}
