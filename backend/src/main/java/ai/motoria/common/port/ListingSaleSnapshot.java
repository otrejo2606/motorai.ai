package ai.motoria.common.port;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.domain.TransferCostPayer;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * What the appointment and notary modules need from a listing (add-citas-y-compraventa, design D1): who sells, which
 * vehicle, its status and the sale terms. No personal data and never the plate.
 *
 * @param transferCostPayer null when the listing does not include the notarial transfer
 */
public record ListingSaleSnapshot(
        UUID listingId,
        UUID sellerId,
        UUID vehicleId,
        String countryCode,
        ListingStatus status,
        String title,
        String brand,
        String model,
        Integer modelYear,
        BigDecimal price,
        String currency,
        boolean includesNotarialTransfer,
        TransferCostPayer transferCostPayer) {

    public boolean isPublished() {
        return status == ListingStatus.PUBLISHED;
    }
}
