package ai.motoria.common.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code verification} (add-respaldo-aliados, design D9): a delivered «Verificar otro carro» report as the
 * coverage module uses it to offer insurance and warranty on the same vehicle.
 */
public interface VerificationReportPort {

    /** A delivered order of this requester; empty for another person's order or one not delivered. */
    Optional<DeliveredReport> findDelivered(UUID orderId, UUID requesterId);

    /**
     * The delivered report behind a share link that can still be read (add-respaldo-aliados D13: the reader may ask the
     * insurance broker about that car). Empty for a malformed, unknown, revoked or expired token.
     */
    default Optional<DeliveredReport> findShared(String token, Instant now) {
        return Optional.empty();
    }

    /**
     * Delivered reports of this requester for a plate («Mi Garaje», add-mi-garaje): the plate is compared by its key
     * (upper case letters and digits only, without dashes or spaces). Latest delivery first.
     */
    default List<DeliveredReport> listDeliveredByPlate(UUID requesterId, String plateKey) {
        return List.of();
    }

    record DeliveredReport(UUID orderId, String code, String plate, String listingUrl, UUID vehicleId, UUID inspectionId,
                           Instant deliveredAt) {
    }
}
