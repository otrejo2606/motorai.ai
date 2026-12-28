package ai.motoria.parts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** A product of an order with the prices fixed when ordering (add-marketplace-accesorios). */
@Entity
@Table(name = "purchase_order_item", schema = "parts")
public class PartsOrderItem {

    public static final int MAX_QUANTITY = 20;

    @Id
    private UUID id;

    @Column(name = "offer_id", nullable = false, updatable = false)
    private UUID offerId;

    @Column(name = "category", nullable = false, length = 40, updatable = false)
    private String category;

    @Column(name = "title", nullable = false, length = 200, updatable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition", nullable = false, length = 12, updatable = false)
    private ProductCondition condition;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 0, updatable = false)
    private BigDecimal unitPrice;

    @Column(name = "install", nullable = false, updatable = false)
    private boolean install;

    @Column(name = "install_price", nullable = false, precision = 12, scale = 0, updatable = false)
    private BigDecimal installPrice;

    @Column(name = "alignment", nullable = false, updatable = false)
    private boolean alignment;

    @Column(name = "alignment_price", nullable = false, precision = 12, scale = 0, updatable = false)
    private BigDecimal alignmentPrice;

    @Column(name = "line_products", nullable = false, precision = 14, scale = 0, updatable = false)
    private BigDecimal lineProducts;

    @Column(name = "line_services", nullable = false, precision = 14, scale = 0, updatable = false)
    private BigDecimal lineServices;

    @Column(name = "position", nullable = false, updatable = false)
    private int position;

    /** add-accesorios-compatibles: kit curated by Motoria this line was bought in, and its discount. */
    @Column(name = "kit_id", updatable = false)
    private UUID kitId;

    /** Lowered when the kit stops being complete and this line forfeits (part of) its discount (audit S6). */
    @Column(name = "discount", nullable = false, precision = 14, scale = 0)
    private BigDecimal discount = BigDecimal.ZERO;

    protected PartsOrderItem() {
    }

    /**
     * A line as the buyer orders it; {@code install} only when the store installs the product, {@code alignment} only
     * for tires installed at the store.
     */
    public record Draft(UUID offerId, String category, String title, ProductCondition condition, int quantity,
                        BigDecimal unitPrice, boolean install, BigDecimal installPrice, boolean alignment,
                        BigDecimal alignmentPrice, UUID kitId, BigDecimal discount) {

        /** A line without kit. */
        public Draft(UUID offerId, String category, String title, ProductCondition condition, int quantity,
                     BigDecimal unitPrice, boolean install, BigDecimal installPrice, boolean alignment,
                     BigDecimal alignmentPrice) {
            this(offerId, category, title, condition, quantity, unitPrice, install, installPrice, alignment,
                    alignmentPrice, null, BigDecimal.ZERO);
        }
    }

    static PartsOrderItem of(Draft draft, int position) {
        if (draft.quantity() < 1 || draft.quantity() > MAX_QUANTITY) {
            throw new IllegalArgumentException("quantity");
        }
        PartsOrderItem item = new PartsOrderItem();
        item.id = UUID.randomUUID();
        item.offerId = Objects.requireNonNull(draft.offerId());
        item.category = Objects.requireNonNull(draft.category());
        item.title = Objects.requireNonNull(draft.title());
        item.condition = Objects.requireNonNull(draft.condition());
        item.quantity = draft.quantity();
        item.unitPrice = Objects.requireNonNull(draft.unitPrice());
        item.install = draft.install();
        item.installPrice = draft.install() ? zero(draft.installPrice()) : BigDecimal.ZERO;
        item.alignment = draft.install() && draft.alignment();
        item.alignmentPrice = item.alignment ? zero(draft.alignmentPrice()) : BigDecimal.ZERO;
        BigDecimal units = BigDecimal.valueOf(draft.quantity());
        item.lineProducts = item.unitPrice.multiply(units);
        item.lineServices = item.installPrice.multiply(units).add(item.alignmentPrice);
        item.position = position;
        BigDecimal discount = zero(draft.discount());
        if (discount.signum() < 0 || discount.compareTo(item.lineProducts) > 0
                || discount.signum() > 0 && draft.kitId() == null) {
            throw new IllegalArgumentException("discount");
        }
        item.kitId = draft.kitId();
        item.discount = discount;
        return item;
    }

    /** Gives up at most {@code upTo} (whole colones) of the kit discount of the line; returns what it gave up. */
    BigDecimal forfeitDiscount(BigDecimal upTo) {
        if (upTo == null || upTo.signum() <= 0 || getDiscount().signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal part = getDiscount().min(upTo.setScale(0, java.math.RoundingMode.DOWN));
        this.discount = getDiscount().subtract(part);
        return part;
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    public UUID getId() {
        return id;
    }

    public UUID getKitId() {
        return kitId;
    }

    public BigDecimal getDiscount() {
        return discount == null ? BigDecimal.ZERO : discount;
    }

    public UUID getOfferId() {
        return offerId;
    }

    public String getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public ProductCondition getCondition() {
        return condition;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public boolean isInstall() {
        return install;
    }

    public BigDecimal getInstallPrice() {
        return installPrice;
    }

    public boolean isAlignment() {
        return alignment;
    }

    public BigDecimal getAlignmentPrice() {
        return alignmentPrice;
    }

    public BigDecimal getLineProducts() {
        return lineProducts;
    }

    public BigDecimal getLineServices() {
        return lineServices;
    }

    public int getPosition() {
        return position;
    }
}
