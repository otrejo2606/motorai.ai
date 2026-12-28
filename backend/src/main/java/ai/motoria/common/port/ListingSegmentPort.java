package ai.motoria.common.port;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code listing} for the «Gama alta y colección» module (add-gama-alta-coleccion): the facts the
 * segment rules read, the segments they decide (stored on the listing for the search, the showcase and the public
 * price) and the seller's WhatsApp for a buyer whose identity was checked by the high-end module.
 */
public interface ListingSegmentPort {

    Optional<Facts> facts(UUID listingId);

    /** Ids of the listings that are not finished (draft, in review or published), after {@code after}, by id. */
    List<UUID> activeListingIds(UUID after, int max);

    /**
     * Stores the segments decided by the rules; {@code priceOnRequest} only applies to a high-end or collection
     * listing.
     */
    void applySegment(UUID listingId, boolean highEnd, boolean collection, boolean priceOnRequest);

    /**
     * wa.me link of the seller for a buyer the caller already allowed (verified identity), counting the click.
     *
     * @throws ai.motoria.common.exception.NotFoundException when the listing is not published or has no WhatsApp
     */
    String sellerWhatsappUrl(UUID listingId);

    /**
     * @param status            listing status (DRAFT, PENDING_REVIEW, PUBLISHED...)
     * @param category          CAR, MOTORCYCLE, TRUCK, VAN, ATV or RV
     * @param catalogMakeCode   make code of the vehicle catalog; null while the listing is not matched
     * @param catalogVersionCode version code of the catalog (it carries the trim words, for example «C200-AMG»)
     */
    record Facts(UUID listingId, UUID sellerId, String status, String category, String title, String brand,
                 String model, String catalogMakeCode, String catalogModelCode, String catalogVersionCode,
                 BigDecimal price, String currency, Integer modelYear, Integer mileage, String publicCode,
                 String province) {

        public boolean published() {
            return "PUBLISHED".equals(status);
        }

        public String displayName() {
            if (title != null && !title.isBlank()) {
                return title;
            }
            StringBuilder name = new StringBuilder();
            for (Object part : new Object[] {brand, model, modelYear}) {
                if (part != null) {
                    name.append(name.isEmpty() ? "" : " ").append(part);
                }
            }
            return name.toString();
        }
    }
}
