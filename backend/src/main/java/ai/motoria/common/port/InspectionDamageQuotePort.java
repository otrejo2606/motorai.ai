package ai.motoria.common.port;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Implemented by {@code inspection} (add-servicios-carro): the damages the AI inspection found, so its owner can ask
 * body shops for a quote of «este arreglo» with the damage and its photos already filled in.
 */
public interface InspectionDamageQuotePort {

    /**
     * @return the counting damages of a COMPLETED inspection whose seller is {@code ownerId}; empty for anyone else (the
     *         inspection is never revealed) or for an inspection not completed
     */
    List<Damage> damagesOfOwner(UUID inspectionId, UUID ownerId);

    /**
     * @param panel      VehiclePanel code
     * @param damageType DamageType code
     * @param severity   DamageSeverity code
     * @param photoMediaIds confirmed media of the inspection photo where the damage was found (may be empty)
     */
    record Damage(UUID findingId, String panel, String damageType, String severity, BigDecimal costMin,
                  BigDecimal costMax, List<UUID> photoMediaIds) {
    }
}
