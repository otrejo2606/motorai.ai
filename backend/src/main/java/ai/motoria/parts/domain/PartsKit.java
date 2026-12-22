package ai.motoria.parts.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Kit curated by Motoria (add-accesorios-compatibles): concrete offers of one or more stores with a quantity each and a
 * discount percentage Motoria gives from its commission. Optional target: traction, body types, make/model and years.
 * The price is always computed with the current prices of the offers.
 */
@Entity
@Table(name = "kit", schema = "parts")
public class PartsKit extends AuditableEntity {

    public static final BigDecimal MAX_DISCOUNT = new BigDecimal("25");
    public static final int MAX_ITEMS = 12;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    @Id
    private UUID id;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "description", length = 300)
    private String description;

    @Column(name = "discount_pct", nullable = false, precision = 4, scale = 2)
    private BigDecimal discountPct;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_drive", length = 14)
    private DriveRequirement targetDrive;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "target_body_types", nullable = false, columnDefinition = "jsonb")
    private List<String> targetBodyTypes = new ArrayList<>();

    @Column(name = "target_make", length = 120)
    private String targetMake;

    @Column(name = "target_model", length = 160)
    private String targetModel;

    @Column(name = "year_from")
    private Integer yearFrom;

    @Column(name = "year_to")
    private Integer yearTo;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "items", nullable = false, columnDefinition = "jsonb")
    private List<Item> items = new ArrayList<>();

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** An offer of the kit and how many units the kit takes (4 tires, 1 snorkel). */
    public record Item(UUID offerId, int quantity) {
    }

    /** What the backoffice writes. */
    public record Data(String name, String description, BigDecimal discountPct, boolean active,
                       DriveRequirement targetDrive, List<String> targetBodyTypes, String targetMake,
                       String targetModel, Integer yearFrom, Integer yearTo, List<Item> items, int sortOrder) {
    }

    protected PartsKit() {
    }

    public static PartsKit create(Data data) {
        PartsKit kit = new PartsKit();
        kit.id = UUID.randomUUID();
        kit.update(data);
        return kit;
    }

    /** @throws IllegalArgumentException with the name of the invalid field */
    public void update(Data data) {
        String cleanName = PartOffer.text(data.name(), 80);
        if (cleanName == null) {
            throw new IllegalArgumentException("name");
        }
        BigDecimal pct = data.discountPct() == null ? BigDecimal.ZERO : data.discountPct();
        if (pct.signum() < 0 || pct.compareTo(MAX_DISCOUNT) > 0) {
            throw new IllegalArgumentException("discountPct");
        }
        List<Item> clean = data.items() == null ? List.of() : List.copyOf(data.items());
        Set<UUID> seen = new HashSet<>();
        if (clean.isEmpty() || clean.size() > MAX_ITEMS || clean.stream().anyMatch(item -> item == null
                || item.offerId() == null || item.quantity() < 1 || item.quantity() > PartsOrderItem.MAX_QUANTITY
                || !seen.add(item.offerId()))) {
            throw new IllegalArgumentException("items");
        }
        String make = data.targetMake() == null || data.targetMake().isBlank() ? null
                : data.targetMake().strip().toUpperCase(Locale.ROOT);
        String model = data.targetModel() == null || data.targetModel().isBlank() ? null
                : data.targetModel().strip().toUpperCase(Locale.ROOT);
        if (model != null && (make == null || !model.startsWith(make + "."))) {
            throw new IllegalArgumentException("target");
        }
        if (data.yearFrom() != null && data.yearTo() != null && data.yearFrom() > data.yearTo()) {
            throw new IllegalArgumentException("years");
        }
        Set<String> bodies = new LinkedHashSet<>();
        if (data.targetBodyTypes() != null) {
            for (String body : data.targetBodyTypes()) {
                if (body == null || !body.strip().toUpperCase(Locale.ROOT).matches("[A-Z_]{2,30}")) {
                    throw new IllegalArgumentException("targetBodyTypes");
                }
                bodies.add(body.strip().toUpperCase(Locale.ROOT));
            }
        }
        this.name = cleanName;
        this.description = PartOffer.text(data.description(), 300);
        this.discountPct = pct.setScale(2, RoundingMode.HALF_UP);
        this.active = data.active();
        this.targetDrive = data.targetDrive();
        this.targetBodyTypes = new ArrayList<>(bodies);
        this.targetMake = make;
        this.targetModel = model;
        this.yearFrom = data.yearFrom();
        this.yearTo = data.yearTo();
        this.items = new ArrayList<>(clean);
        this.sortOrder = data.sortOrder();
    }

    /** Whether a vehicle is in the target of the kit (unknown data of the vehicle never matches a target). */
    public boolean targets(String makeCode, String modelCode, Integer year, String drivetrain, String bodyType) {
        if (targetDrive != null && !targetDrive.satisfiedBy(drivetrain)) {
            return false;
        }
        if (!targetBodyTypes.isEmpty() && (bodyType == null || !targetBodyTypes.contains(bodyType))) {
            return false;
        }
        if (targetMake != null && !targetMake.equalsIgnoreCase(Objects.requireNonNullElse(makeCode, ""))) {
            return false;
        }
        if (targetModel != null && !targetModel.equalsIgnoreCase(Objects.requireNonNullElse(modelCode, ""))) {
            return false;
        }
        if ((yearFrom != null || yearTo != null) && year == null) {
            return false;
        }
        return (yearFrom == null || year >= yearFrom) && (yearTo == null || year <= yearTo);
    }

    /** Discount of a product amount at the kit percentage, rounded to colones. */
    public BigDecimal discountOf(BigDecimal amount) {
        return amount.multiply(discountPct).divide(HUNDRED, 0, RoundingMode.HALF_UP);
    }

    public Item item(UUID offerId) {
        return items.stream().filter(item -> item.offerId().equals(offerId)).findFirst().orElse(null);
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getDiscountPct() {
        return discountPct;
    }

    public boolean isActive() {
        return active;
    }

    public DriveRequirement getTargetDrive() {
        return targetDrive;
    }

    public List<String> getTargetBodyTypes() {
        return List.copyOf(targetBodyTypes);
    }

    public String getTargetMake() {
        return targetMake;
    }

    public String getTargetModel() {
        return targetModel;
    }

    public Integer getYearFrom() {
        return yearFrom;
    }

    public Integer getYearTo() {
        return yearTo;
    }

    public List<Item> getItems() {
        return List.copyOf(items);
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
