package ai.motoria.common.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code verification} (add-respaldo-aliados, design D9): a delivered «Verificar otro carro» report as the
 * coverage module uses it to offer insurance and warranty on the same vehicle.
 */
public interface VerificationReportPort {

    /** A delivered order of this requester; empty for another person's order or one not delivered. */
    Optional<DeliveredReport> findDelivered(UUID orderId, UUID requesterId);

    record DeliveredReport(UUID orderId, String code, String plate, String listingUrl, UUID vehicleId, UUID inspectionId,
                           Instant deliveredAt) {
    }
}
