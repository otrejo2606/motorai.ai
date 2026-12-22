package ai.motoria.common.port;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code inspection} (add-marketplace-accesorios): the defects of the latest TIVE card of DEKRA that
 * Motoria confirmed, for the warnings of the marketplace (tires, brakes, lights…; the marketplace decides which
 * category each defect belongs to). Only confirmed cards count; the card number, VIN and plate are never returned.
 */
public interface TiveDefectSignalPort {

    /** Latest confirmed card of a listing, when it has defects. */
    Optional<DefectSignal> forListing(UUID listingId);

    /** Latest confirmed card whose plate is this one (a car of «Mi Garaje»), when it has defects. */
    Optional<DefectSignal> forPlate(String plateKey);

    /**
     * @param listingId listing the card belongs to
     * @param brand     make printed on the card, e.g. MITSUBISHI
     * @param style     commercial model printed on the card, e.g. OUTLANDER
     */
    record DefectSignal(UUID listingId, LocalDate inspectionDate, String brand, String style, String model,
                        Integer modelYear, List<Defect> defects) {
    }

    /**
     * @param code        point of the manual (8.3)
     * @param group       group of the manual as printed (Llantas)
     * @param description as printed, e.g. «(8.3.4) Desgaste anormal en la banda de rodadura - 2º Eje»
     * @param rating      LEVE, GRAVE or MUY_GRAVE
     */
    record Defect(String code, String group, String description, String rating) {
    }
}
