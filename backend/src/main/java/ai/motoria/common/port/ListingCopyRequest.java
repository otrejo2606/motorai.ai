package ai.motoria.common.port;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Only the data the copy may use: verified registry attributes (never owner data) and what the seller declared.
 * {@code features} are readable labels of the declared catalog equipment and {@code technicalSpecs} the declared
 * technical sheet as readable key and value pairs (add-caracteristicas-vehiculo, design D2 and D8; they replace the
 * former {@code declaredEquipment} codes). The free extra equipment text, marchamo and RTV are not sent.
 */
public record ListingCopyRequest(
        UUID listingId,
        String language,
        Map<String, String> registryAttributes,
        Integer mileage,
        String transmission,
        String province,
        List<String> features,
        Map<String, String> technicalSpecs,
        String maintenanceHistory,
        boolean negotiable,
        BigDecimal price) {
}
