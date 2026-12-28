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
 * @param priceOnRequest    «Precio a consultar» (add-gama-alta-coleccion): the price is not public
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
        TransferCostPayer transferCostPayer,
        boolean priceOnRequest) {

    /** Without «Precio a consultar» (callers written before add-gama-alta-coleccion). */
    public ListingSaleSnapshot(UUID listingId, UUID sellerId, UUID vehicleId, String countryCode, ListingStatus status,
                               String title, String brand, String model, Integer modelYear, BigDecimal price,
                               String currency, boolean includesNotarialTransfer,
                               TransferCostPayer transferCostPayer) {
        this(listingId, sellerId, vehicleId, countryCode, status, title, brand, model, modelYear, price, currency,
                includesNotarialTransfer, transferCostPayer, false);
    }

    public boolean isPublished() {
        return status == ListingStatus.PUBLISHED;
    }

    /**
     * The price a buyer may see: null for a «Precio a consultar» listing. {@link #price()} is for the seller's own
     * processes (the notarial transfer) and must never be shown to or computed for a buyer.
     */
    public BigDecimal publicPrice() {
        return priceOnRequest ? null : price;
    }
}
