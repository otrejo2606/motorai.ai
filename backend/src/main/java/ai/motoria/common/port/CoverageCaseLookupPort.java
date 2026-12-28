package ai.motoria.common.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code coverage} (add-whatsapp-asistente, design D6): status of a request to a partner (MOT-XXXXX) or
 * of a claim (MOT-A-XXXXX) by its code, with the owner so the caller can check who asks.
 */
public interface CoverageCaseLookupPort {

    Optional<CaseStatus> findByCode(String code);

    enum CaseKind {
        PARTNER_REQUEST,
        CLAIM
    }

    /**
     * @param product    for a request: "seguro", "garantía" or "financiamiento"; null for a claim
     * @param statusText status already in Spanish, as the notices say it
     */
    record CaseStatus(CaseKind kind, UUID id, String code, String product, String status, String statusText,
                      UUID ownerId, Instant updatedAt) {
    }
}
