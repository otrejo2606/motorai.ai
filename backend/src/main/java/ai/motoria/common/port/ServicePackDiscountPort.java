package ai.motoria.common.port;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.UUID;

/**
 * Implemented by {@code carservice} (audit S6): what the marketplace needs of «Servicios para su carro» when the buyer
 * gives up a product order of a mixed pack. A pack is discounted only when it is bought complete, so the services of
 * the pack that remain lose their discount and the difference is withheld from the refund of the order.
 * <p>
 * Both calls join the caller's transaction and lock the bookings of the purchase. To avoid deadlocks every flow locks
 * the bookings of a purchase BEFORE its orders: the marketplace calls {@link #packDiscountAtStake} before it locks
 * its own orders.
 */
public interface ServicePackDiscountPort {

    /** Pack discount the paid bookings of the purchase still carry for these kits; zero when there is none. */
    BigDecimal packDiscountAtStake(UUID purchaseId, Collection<UUID> kitIds);

    /**
     * The bookings of the purchase forfeit up to {@code upTo} of the discount of these kits (they go back towards
     * their price without discount; the partner's payout does not change).
     *
     * @return what was forfeited
     */
    BigDecimal forfeitPackDiscount(UUID purchaseId, Collection<UUID> kitIds, BigDecimal upTo);
}
