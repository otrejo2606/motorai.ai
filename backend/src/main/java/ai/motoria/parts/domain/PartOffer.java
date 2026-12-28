package ai.motoria.parts.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Product of a store (add-marketplace-accesorios): a product of a category (brand, line, condition, attributes of the
 * category, tire size in the tire category, photos, compatibility) with its price per unit in CRC, stock, delivery
 * options, installation (and for tires alignment) prices and location. The store pauses and reactivates it;
 * the backoffice can block it (moderation, with a note) and sponsor it for a period. Invalid data throws
 * {@link IllegalArgumentException} with the field name.
 */
@Entity
@Table(name = "offer", schema = "parts")
public class PartOffer extends AuditableEntity {

    public static final int MAX_STOCK = 100_000;
    public static final BigDecimal MAX_PRICE = new BigDecimal("10000000");
    public static final int MAX_WARRANTY_MONTHS = 120;
    public static final int MAX_FITS = 40;
    public static final int MAX_PHOTOS = 6;

    @Id
    private UUID id;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "category", nullable = false, length = 40)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition", nullable = false, length = 12)
    private ProductCondition condition;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private OfferStatus status;

    @Column(name = "brand_id")
    private UUID brandId;

    @Column(name = "line", nullable = false, length = 80)
    private String line;

    @Column(name = "sku", length = 40)
    private String sku;

    @Embedded
    private TireSpec tire;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "attributes", nullable = false, columnDefinition = "jsonb")
    private Map<String, String> attributes = new LinkedHashMap<>();

    @Column(name = "universal", nullable = false)
    private boolean universal;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "compat", nullable = false, columnDefinition = "jsonb")
    private List<VehicleFit> compat = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "photos", nullable = false, columnDefinition = "jsonb")
    private List<String> photos = new ArrayList<>();

    @Column(name = "warranty_months")
    private Integer warrantyMonths;

    @Column(name = "price", nullable = false, precision = 12, scale = 0)
    private BigDecimal price;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "stock", nullable = false)
    private int stock;

    @Column(name = "install_at_store", nullable = false)
    private boolean installAtStore;

    @Column(name = "pickup", nullable = false)
    private boolean pickup;

    @Column(name = "shipping", nullable = false)
    private boolean shipping;

    @Column(name = "install_price", nullable = false, precision = 12, scale = 0)
    private BigDecimal installPrice;

    @Column(name = "alignment_price", nullable = false, precision = 12, scale = 0)
    private BigDecimal alignmentPrice;

    @Column(name = "shipping_price", precision = 12, scale = 0)
    private BigDecimal shippingPrice;

    @Column(name = "province", nullable = false, length = 40)
    private String province;

    @Column(name = "canton", nullable = false, length = 60)
    private String canton;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "moderation_note", length = 500)
    private String moderationNote;

    @Column(name = "sponsored_from")
    private LocalDate sponsoredFrom;

    @Column(name = "sponsored_until")
    private LocalDate sponsoredUntil;

    @Enumerated(EnumType.STRING)
    @Column(name = "required_drive", length = 14)
    private DriveRequirement requiredDrive;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "body_types", nullable = false, columnDefinition = "jsonb")
    private List<String> bodyTypes = new ArrayList<>();

    @Column(name = "fit_note", length = 120)
    private String fitNote;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PartOffer() {
    }

    public static PartOffer create(UUID storeId, OfferData data) {
        PartOffer offer = new PartOffer();
        offer.id = UUID.randomUUID();
        offer.storeId = Objects.requireNonNull(storeId);
        offer.status = OfferStatus.ACTIVE;
        offer.currency = "CRC";
        offer.update(data);
        return offer;
    }

    public void update(OfferData data) {
        if (data.category() == null || !PartCategory.CODE.matcher(data.category()).matches()) {
            throw new IllegalArgumentException("category");
        }
        if (data.condition() == null) {
            throw new IllegalArgumentException("condition");
        }
        if (data.condition() == ProductCondition.REFURBISHED
                && (data.warrantyMonths() == null || data.warrantyMonths() <= 0)) {
            throw new IllegalArgumentException("warrantyMonths");
        }
        List<VehicleFit> fits = data.compat() == null ? List.of() : List.copyOf(data.compat());
        if (fits.size() > MAX_FITS) {
            throw new IllegalArgumentException("compat");
        }
        List<String> cleanPhotos = data.photos() == null ? List.of() : data.photos().stream()
                .filter(url -> url != null && !url.isBlank()).map(String::strip).distinct().toList();
        if (cleanPhotos.size() > MAX_PHOTOS || cleanPhotos.stream().anyMatch(url -> url.length() > 500
                || !(url.startsWith("https://") || url.startsWith("http://") || url.startsWith("/")))) {
            throw new IllegalArgumentException("photos");
        }
        String cleanLine = text(data.line(), 80);
        if (cleanLine == null) {
            throw new IllegalArgumentException("line");
        }
        if (!positive(data.price()) || data.price().compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException("price");
        }
        if (data.stock() < 0 || data.stock() > MAX_STOCK) {
            throw new IllegalArgumentException("stock");
        }
        if (!data.installAtStore() && !data.pickup() && !data.shipping()) {
            throw new IllegalArgumentException("delivery");
        }
        if (data.warrantyMonths() != null && (data.warrantyMonths() < 0
                || data.warrantyMonths() > MAX_WARRANTY_MONTHS)) {
            throw new IllegalArgumentException("warrantyMonths");
        }
        BigDecimal install = money(data.installPrice(), "installPrice");
        BigDecimal alignment = money(data.alignmentPrice(), "alignmentPrice");
        BigDecimal ship = data.shippingPrice() == null ? null : money(data.shippingPrice(), "shippingPrice");
        String cleanProvince = text(data.province(), 40);
        String cleanCanton = text(data.canton(), 60);
        if (cleanProvince == null) {
            throw new IllegalArgumentException("province");
        }
        if (cleanCanton == null) {
            throw new IllegalArgumentException("canton");
        }
        this.category = data.category();
        this.condition = data.condition();
        this.attributes = new LinkedHashMap<>(data.attributes() == null ? Map.of() : data.attributes());
        this.universal = data.universal();
        this.compat = new ArrayList<>(data.universal() ? List.of() : fits);
        this.photos = new ArrayList<>(cleanPhotos);
        this.brandId = data.brandId();
        this.line = cleanLine;
        this.sku = text(data.sku(), 40);
        this.tire = data.tire();
        this.warrantyMonths = data.warrantyMonths() == null || data.warrantyMonths() == 0 ? null
                : data.warrantyMonths();
        this.price = data.price().setScale(0, RoundingMode.HALF_UP);
        this.stock = data.stock();
        this.installAtStore = data.installAtStore();
        this.pickup = data.pickup();
        this.shipping = data.shipping();
        this.installPrice = install;
        this.alignmentPrice = alignment;
        this.shippingPrice = ship;
        this.province = cleanProvince;
        this.canton = cleanCanton;
        this.description = text(data.description(), 1000);
    }

    /**
     * Compatibility requirements besides the vehicles of {@code compat} (add-accesorios-compatibles): the traction it
     * needs, the body types it is made for (empty: any) and a note the buyer sees («Calza con nivelación de 1"»).
     *
     * @throws IllegalArgumentException «bodyTypes» or «fitNote»
     */
    public void requirements(DriveRequirement drive, java.util.Collection<String> bodies, String note) {
        java.util.Set<String> clean = new java.util.LinkedHashSet<>();
        if (bodies != null) {
            for (String body : bodies) {
                String value = body == null ? "" : body.strip().toUpperCase(java.util.Locale.ROOT);
                if (!value.matches("[A-Z_]{2,30}")) {
                    throw new IllegalArgumentException("bodyTypes");
                }
                clean.add(value);
            }
        }
        if (clean.size() > 12) {
            throw new IllegalArgumentException("bodyTypes");
        }
        if (note != null && note.strip().length() > 120) {
            throw new IllegalArgumentException("fitNote");
        }
        this.requiredDrive = drive;
        this.bodyTypes = new ArrayList<>(clean);
        this.fitNote = text(note, 120);
    }

    /** The store pauses its offer (not a blocked one). */
    public void pause() {
        if (status == OfferStatus.BLOCKED) {
            throw new IllegalStateException("A blocked offer is reactivated by the backoffice");
        }
        status = OfferStatus.PAUSED;
    }

    /** The store reactivates its offer (not a blocked one). */
    public void activate() {
        if (status == OfferStatus.BLOCKED) {
            throw new IllegalStateException("A blocked offer is reactivated by the backoffice");
        }
        status = OfferStatus.ACTIVE;
    }

    /** Backoffice moderation: hidden with a note the store sees. */
    public void block(String note) {
        String clean = text(note, 500);
        if (clean == null) {
            throw new IllegalArgumentException("note");
        }
        status = OfferStatus.BLOCKED;
        moderationNote = clean;
    }

    /** Backoffice: lifts the block; the offer stays paused until the store reactivates it. */
    public void unblock() {
        if (status != OfferStatus.BLOCKED) {
            throw new IllegalStateException("The offer is not blocked");
        }
        status = OfferStatus.PAUSED;
        moderationNote = null;
    }

    public void sponsor(LocalDate from, LocalDate until) {
        if (from == null || until == null || from.isAfter(until)) {
            throw new IllegalArgumentException("sponsorship");
        }
        sponsoredFrom = from;
        sponsoredUntil = until;
    }

    public void endSponsorship() {
        sponsoredFrom = null;
        sponsoredUntil = null;
    }

    public boolean sponsoredOn(LocalDate day) {
        return sponsoredFrom != null && !day.isBefore(sponsoredFrom) && !day.isAfter(sponsoredUntil);
    }

    public boolean hasWarranty() {
        return warrantyMonths != null && warrantyMonths > 0;
    }

    public boolean offers(DeliveryOption option) {
        return switch (option) {
            case STORE_INSTALL -> installAtStore;
            case PICKUP, PARTNER_WORKSHOP -> pickup;
            case SHIPPING -> shipping;
        };
    }

    /** Holds units for an order; false when there are not enough. */
    public boolean takeStock(int quantity) {
        if (quantity <= 0 || quantity > stock) {
            return false;
        }
        stock -= quantity;
        return true;
    }

    /** Gives back the units of an order that will not be delivered. */
    public void releaseStock(int quantity) {
        stock = Math.min(MAX_STOCK, stock + Math.max(0, quantity));
    }

    /** Whether it fits a car of this make, model and year (universal products fit every car). */
    public boolean fits(String makeCode, String modelCode, Integer year) {
        return universal || compat.stream().anyMatch(fit -> fit.fits(makeCode, modelCode, year));
    }

    /** Text the buyer sees: brand, line and, for tires, the size. */
    public String title(String brandName) {
        StringBuilder title = new StringBuilder();
        if (brandName != null) {
            title.append(brandName).append(' ');
        }
        title.append(line);
        if (tire != null) {
            title.append(' ').append(tire.size().label());
        }
        return title.length() > 200 ? title.substring(0, 200) : title.toString();
    }

    private static boolean positive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    private static BigDecimal money(BigDecimal value, String field) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value.signum() < 0 || value.compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException(field);
        }
        return value.setScale(0, RoundingMode.HALF_UP);
    }

    static String text(String value, int max) {
        if (value == null) {
            return null;
        }
        String clean = value.strip();
        if (clean.isEmpty()) {
            return null;
        }
        return clean.length() > max ? clean.substring(0, max) : clean;
    }

    public UUID getId() {
        return id;
    }

    public UUID getStoreId() {
        return storeId;
    }

    public String getCategory() {
        return category;
    }

    public ProductCondition getCondition() {
        return condition;
    }

    public Map<String, String> getAttributes() {
        return Map.copyOf(attributes);
    }

    public boolean isUniversal() {
        return universal;
    }

    public List<VehicleFit> getCompat() {
        return List.copyOf(compat);
    }

    public List<String> getPhotos() {
        return List.copyOf(photos);
    }

    public OfferStatus getStatus() {
        return status;
    }

    public UUID getBrandId() {
        return brandId;
    }

    public String getLine() {
        return line;
    }

    public String getSku() {
        return sku;
    }

    public TireSpec getTire() {
        return tire;
    }

    public Integer getWarrantyMonths() {
        return warrantyMonths;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getCurrency() {
        return currency;
    }

    public int getStock() {
        return stock;
    }

    public boolean isInstallAtStore() {
        return installAtStore;
    }

    public boolean isPickup() {
        return pickup;
    }

    public boolean isShipping() {
        return shipping;
    }

    public BigDecimal getInstallPrice() {
        return installPrice;
    }

    public BigDecimal getAlignmentPrice() {
        return alignmentPrice;
    }

    public BigDecimal getShippingPrice() {
        return shippingPrice;
    }

    public String getProvince() {
        return province;
    }

    public String getCanton() {
        return canton;
    }

    public String getDescription() {
        return description;
    }

    public String getModerationNote() {
        return moderationNote;
    }

    public LocalDate getSponsoredFrom() {
        return sponsoredFrom;
    }

    public LocalDate getSponsoredUntil() {
        return sponsoredUntil;
    }

    public DriveRequirement getRequiredDrive() {
        return requiredDrive;
    }

    public List<String> getBodyTypes() {
        return bodyTypes == null ? List.of() : List.copyOf(bodyTypes);
    }

    public String getFitNote() {
        return fitNote;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
