package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * What the comparator, the fair price and the buyer assistant read of a listing (add-comparador-precio, design D2). No
 * personal data, never the plate nor the seller. Enumerations travel as their code (null when not declared).
 *
 * @param status             PUBLISHED or SOLD (the port never returns drafts or listings in review)
 * @param features           codes of the declared equipment (VehicleFeature), in catalog order
 * @param certificationLevel level of the certificate only while it is valid; null otherwise
 * @param inspectionId       inspection of that valid certificate (to read its damages); null otherwise
 * @param sponsored          listing featured now by a paid plan (add-promocion-redes); only a label for the buyer, the
 *                           rules never rank by it (design D7)
 * @param statusChangedAt    last change of the listing; for a SOLD listing, the approximate sale date
 * @param catalogModelCode   catalog model (add-catalogo-vehiculos); null while not matched
 * @param catalogVersionCode catalog version; null while not matched or not chosen
 */
public record MarketListing(
        UUID id,
        String status,
        String countryCode,
        String category,
        String title,
        String brand,
        String model,
        Integer modelYear,
        Integer mileage,
        BigDecimal price,
        String currency,
        String bodyType,
        String fuel,
        String transmission,
        String drivetrain,
        String usage,
        String province,
        Integer doors,
        Integer seats,
        Integer engineDisplacementCc,
        String origin,
        String condition,
        Boolean taxPaid,
        Boolean inspectionCurrent,
        boolean negotiable,
        String trustLevel,
        List<String> features,
        String certificationLevel,
        int certificationRank,
        UUID inspectionId,
        boolean sponsored,
        String coverPhotoUrl,
        Instant publishedAt,
        Instant statusChangedAt,
        String catalogModelCode,
        String catalogVersionCode) {

    public static final String PUBLISHED = "PUBLISHED";
    public static final String SOLD = "SOLD";

    public MarketListing {
        features = features == null ? List.of() : List.copyOf(features);
    }

    /** Without catalog codes (listings not matched yet, fixtures written before add-catalogo-vehiculos). */
    public MarketListing(UUID id, String status, String countryCode, String category, String title, String brand,
                         String model, Integer modelYear, Integer mileage, BigDecimal price, String currency,
                         String bodyType, String fuel, String transmission, String drivetrain, String usage,
                         String province, Integer doors, Integer seats, Integer engineDisplacementCc, String origin,
                         String condition, Boolean taxPaid, Boolean inspectionCurrent, boolean negotiable,
                         String trustLevel, List<String> features, String certificationLevel, int certificationRank,
                         UUID inspectionId, boolean sponsored, String coverPhotoUrl, Instant publishedAt,
                         Instant statusChangedAt) {
        this(id, status, countryCode, category, title, brand, model, modelYear, mileage, price, currency, bodyType,
                fuel, transmission, drivetrain, usage, province, doors, seats, engineDisplacementCc, origin, condition,
                taxPaid, inspectionCurrent, negotiable, trustLevel, features, certificationLevel, certificationRank,
                inspectionId, sponsored, coverPhotoUrl, publishedAt, statusChangedAt, null, null);
    }

    public boolean isPublished() {
        return PUBLISHED.equals(status);
    }

    public boolean isSold() {
        return SOLD.equals(status);
    }

    public int featureCount() {
        return features.size();
    }

    /** The same listing with its price expressed in another currency (audit finding 5: comparables by value). */
    public MarketListing withPrice(BigDecimal newPrice, String newCurrency) {
        return new MarketListing(id, status, countryCode, category, title, brand, model, modelYear, mileage, newPrice,
                newCurrency, bodyType, fuel, transmission, drivetrain, usage, province, doors, seats,
                engineDisplacementCc, origin, condition, taxPaid, inspectionCurrent, negotiable, trustLevel, features,
                certificationLevel, certificationRank, inspectionId, sponsored, coverPhotoUrl, publishedAt,
                statusChangedAt, catalogModelCode, catalogVersionCode);
    }
}
