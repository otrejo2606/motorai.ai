package ai.motoria.notary.event;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.notary.domain.TransferStatus;

import java.util.UUID;

/**
 * No personal data: a future consumer reads what it needs with the ids.
 */
public record TransferPayload(
        UUID transferId,
        UUID listingId,
        UUID buyerId,
        UUID sellerId,
        UUID notaryUserId,
        TransferStatus status,
        TransferCostPayer costPayer) {
}
