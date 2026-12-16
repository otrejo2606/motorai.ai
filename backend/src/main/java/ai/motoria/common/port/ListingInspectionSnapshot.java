package ai.motoria.common.port;

import java.util.List;
import java.util.UUID;

/**
 * @param status  listing status (DRAFT, PENDING_REVIEW, PUBLISHED, SOLD, EXPIRED, REJECTED)
 * @param mileage kilometers declared by the seller
 * @param photos  photo of each protocol slot attached to the listing
 */
public record ListingInspectionSnapshot(
        UUID listingId,
        UUID sellerId,
        UUID vehicleId,
        String countryCode,
        String status,
        Integer mileage,
        List<ListingPhotoRef> photos,
        String category) {

    /** AI inspection and certification only exist for cars for now (add-motos-cuadraciclos). */
    public boolean isCar() {
        return category == null || "CAR".equals(category) || "TRUCK".equals(category) || "VAN".equals(category);
    }

    public boolean isActive() {
        return "DRAFT".equals(status) || "PENDING_REVIEW".equals(status) || "PUBLISHED".equals(status);
    }
}
