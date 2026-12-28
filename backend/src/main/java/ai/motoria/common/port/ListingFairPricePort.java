package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Implemented by {@code listing} for the {@code ai} module (add-disponibilidad-publica-precio-tarjeta): the last fair
 * price verdict of each listing, so the card of the search shows «Precio justo» or «Bajo el mercado» without computing
 * the fair price on every search.
 */
public interface ListingFairPricePort {

    /**
     * Ids of the PUBLISHED listings whose verdict was never computed or was computed before {@code checkedBefore}, by
     * id, after {@code afterId} (null for the first page).
     */
    List<UUID> listingsToRefresh(Instant checkedBefore, UUID afterId, int max);

    /**
     * Stores the verdict with a bulk update that does not touch the audit columns. It is written only while the listing
     * keeps the price and the currency the verdict was computed with, so a verdict of an old price never lands after a
     * change of the price.
     *
     * @return true when the verdict was written
     */
    boolean saveVerdict(Verdict verdict);

    /**
     * @param position  BELOW, WITHIN or ABOVE; null when the estimate has no range or its confidence is low
     * @param checkedAt when it was computed (always present, with or without a position)
     * @param price     asking price the verdict was computed with
     * @param currency  currency of that price
     */
    record Verdict(UUID listingId, String position, Instant checkedAt, BigDecimal price, String currency) {
    }
}
