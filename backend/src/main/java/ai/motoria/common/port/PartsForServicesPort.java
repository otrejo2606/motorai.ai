package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code parts} (add-servicios-carro): what the car services module needs of the marketplace for the
 * mixed packs (a kit of Motoria with products and services) and the optional installation of a product. The products
 * are placed as orders of the marketplace (stock held, kit discount, settlement of the store) under the purchase of the
 * services module, which opens ONE charge for products and services; the parts module never opens a charge for them.
 */
public interface PartsForServicesPort {

    /** Active kits of Motoria that carry services (mixed packs), in their order. */
    List<Pack> activePacks();

    /** A kit by id, active or not; empty when it does not exist. */
    Optional<Pack> pack(UUID kitId);

    Optional<Product> product(UUID offerId);

    /** Body type of the model data of Motoria (wheel specs) for a make, model and year; empty when unknown. */
    Optional<String> bodyType(String makeCode, String modelCode, Integer year);

    /**
     * Places the products as orders (one per store) under {@code purchaseId}: holds the stock, applies the kit discount
     * when the whole kit is there and leaves them PENDING_PAYMENT. Joins the caller's transaction.
     */
    Placement place(UUID purchaseId, UUID buyerId, List<Line> lines, UUID garageCarId, LocalDate preferredDate);

    void attachCharge(UUID purchaseId, UUID chargeId);

    /** The charge of the purchase was paid: false when an order can no longer take it (the payment is refunded). */
    boolean paid(UUID purchaseId, UUID chargeId);

    void unpaid(UUID purchaseId, UUID chargeId);

    /**
     * @param category slug of the category of the marketplace
     * @param installable whether the category may be installed at an allied workshop
     */
    record Product(UUID offerId, UUID storeId, String storeName, String title, String category, BigDecimal price,
                   int stock, boolean active, boolean installable, String photoUrl, boolean pickup, boolean shipping) {
    }

    record PackProduct(Product product, int quantity) {
    }

    record Pack(UUID id, String name, String description, BigDecimal discountPct, boolean active,
                List<String> targetBodyTypes, List<PackProduct> products, List<UUID> serviceIds, int sortOrder) {
    }

    /** A product line of the checkout; {@code kitId} marks the lines bought as a pack. */
    record Line(UUID offerId, int quantity, UUID kitId) {
    }

    record Placement(List<UUID> orderIds, BigDecimal total, BigDecimal discount) {
    }
}
