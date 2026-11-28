package ai.motoria.notary.dto;

import ai.motoria.common.port.OwnershipMatch;

import java.util.List;
import java.util.UUID;

/**
 * ADMIN view of one application (GET /admin/notaries/{id}). The identity number is decrypted only here, to check it
 * against the public DNN and Colegio lookups; every read is audited. {@code identityMatch} compares it with the verified
 * identity of the user profile (keyed hash), {@code identityRank} is the profile identity level (1 to 3).
 *
 * @param idNumber null when the encryption key is not available
 */
public record AdminNotaryDetailResponse(
        NotaryApplicationResponse application,
        UUID userId,
        String idNumber,
        Integer identityRank,
        OwnershipMatch identityMatch,
        String reviewedBy,
        List<NotaryStatusChangeResponse> history) {
}
