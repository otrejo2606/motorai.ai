package ai.motoria.notary.event;

import java.util.List;
import java.util.UUID;

/**
 * @param credentials codes of the certifications that are no longer in force (BAR_STANDING, DNN_HABILITATION,
 *                    DIGITAL_SIGNATURE, LIABILITY_POLICY)
 */
public record NotaryLapsedPayload(UUID applicationId, UUID userId, List<String> credentials) {
}
