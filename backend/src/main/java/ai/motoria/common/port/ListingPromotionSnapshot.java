package ai.motoria.common.port;

import ai.motoria.common.domain.ListingStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public face of a listing for promotion (add-promocion-redes): the same data the portal already publishes. Never the
 * plate, the VIN nor personal data of the seller; {@code sellerId} is only used to authorize the seller.
 *
 * @param province           code of the province, null when not declared
 * @param transmission       code of the transmission, null when not declared
 * @param fuel               code of the fuel, null when not declared
 * @param certificationLevel code of the certificate only while it is valid, null otherwise
 * @param featuredUntil      end of the featured placement, null when the listing is not featured now
 * @param photos             public photos in protocol order
 */
public record ListingPromotionSnapshot(
        UUID listingId,
        UUID sellerId,
        ListingStatus status,
        String countryCode,
        String title,
        String brand,
        String model,
        Integer modelYear,
        Integer mileage,
        BigDecimal price,
        String currency,
        String province,
        String transmission,
        String fuel,
        String certificationLevel,
        Instant featuredUntil,
        List<Photo> photos) {

    public boolean isPublished() {
        return status == ListingStatus.PUBLISHED;
    }

    /**
     * @param mediaId   private original, read through {@link MediaPort} with a logged purpose
     * @param publicUrl metadata-free public copy
     */
    public record Photo(String slot, UUID mediaId, String publicUrl) {
    }
}
