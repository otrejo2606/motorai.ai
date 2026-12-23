package ai.motoria.carservice.domain;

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
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * A service a partner publishes (add-servicios-carro, design D2): a price per vehicle size (a size without price is
 * not offered), duration, what it includes, warranty and an optional surcharge to do it at the customer's place. For
 * a quoted category (BODY_PAINT, WRAP) the prices are a reference «desde»; the real price comes in the quote.
 */
@Entity
@Table(name = "service", schema = "servicios")
public class CarService extends AuditableEntity {

    public static final BigDecimal MAX_PRICE = new BigDecimal("50000000");
    public static final BigDecimal MAX_SURCHARGE = new BigDecimal("200000");
    public static final int MAX_INCLUDES = 8;
    public static final int MAX_COLORS = 24;
    private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");
    private static final Pattern SLUG = Pattern.compile("[a-z0-9-]{2,40}");

    @Id
    private UUID id;

    @Column(name = "partner_id", nullable = false, updatable = false)
    private UUID partnerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private ServiceCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "booking_mode", nullable = false, length = 10)
    private BookingMode bookingMode;

    @Column(name = "title", nullable = false, length = 120)
    private String title;

    @Column(name = "summary", length = 400)
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "includes", nullable = false, columnDefinition = "jsonb")
    private List<String> includes = new ArrayList<>();

    @Column(name = "warranty", length = 200)
    private String warranty;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "prices", nullable = false, columnDefinition = "jsonb")
    private Map<String, BigDecimal> prices = new LinkedHashMap<>();

    @Column(name = "mobile_available", nullable = false)
    private boolean mobileAvailable;

    @Column(name = "mobile_surcharge", precision = 12, scale = 2)
    private BigDecimal mobileSurcharge;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "colors", nullable = false, columnDefinition = "jsonb")
    private List<Color> colors = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "finishes", nullable = false, columnDefinition = "jsonb")
    private List<String> finishes = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "install_categories", nullable = false, columnDefinition = "jsonb")
    private List<String> installCategories = new ArrayList<>();

    /** Which maintenance it is; only (and always) in the category MAINTENANCE (V123). */
    @Enumerated(EnumType.STRING)
    @Column(name = "maintenance_kind", length = 30)
    private MaintenanceKind maintenanceKind;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private ServiceStatus status;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** A wrap color the partner offers. */
    public record Color(String hex, String name) {
    }

    /** What the partner writes. */
    public record Data(ServiceCategory category, String title, String summary, List<String> includes, String warranty,
                       int durationMinutes, Map<VehicleSize, BigDecimal> prices, boolean mobileAvailable,
                       BigDecimal mobileSurcharge, List<Color> colors, List<WrapFinish> finishes,
                       List<String> installCategories, int sortOrder, MaintenanceKind maintenanceKind) {

        /** Every category but MAINTENANCE: no maintenance kind. */
        public Data(ServiceCategory category, String title, String summary, List<String> includes, String warranty,
                    int durationMinutes, Map<VehicleSize, BigDecimal> prices, boolean mobileAvailable,
                    BigDecimal mobileSurcharge, List<Color> colors, List<WrapFinish> finishes,
                    List<String> installCategories, int sortOrder) {
            this(category, title, summary, includes, warranty, durationMinutes, prices, mobileAvailable,
                    mobileSurcharge, colors, finishes, installCategories, sortOrder, null);
        }
    }

    protected CarService() {
    }

    public static CarService create(UUID partnerId, Data data) {
        CarService service = new CarService();
        service.id = UUID.randomUUID();
        service.partnerId = Objects.requireNonNull(partnerId);
        service.status = ServiceStatus.ACTIVE;
        service.update(data);
        return service;
    }

    /** @throws IllegalArgumentException with the name of the invalid field */
    public void update(Data data) {
        if (data.category() == null || this.category != null && data.category() != this.category) {
            throw new IllegalArgumentException("category");
        }
        String cleanTitle = text(data.title(), 120);
        if (cleanTitle == null || cleanTitle.length() < 3) {
            throw new IllegalArgumentException("title");
        }
        List<String> cleanIncludes = new ArrayList<>();
        if (data.includes() != null) {
            for (String line : data.includes()) {
                String clean = text(line, 120);
                if (clean != null) {
                    cleanIncludes.add(clean);
                }
            }
        }
        if (cleanIncludes.size() > MAX_INCLUDES) {
            throw new IllegalArgumentException("includes");
        }
        if (data.durationMinutes() < 15 || data.durationMinutes() > 43200) {
            throw new IllegalArgumentException("durationMinutes");
        }
        Map<String, BigDecimal> cleanPrices = new LinkedHashMap<>();
        Map<VehicleSize, BigDecimal> sorted = new EnumMap<>(VehicleSize.class);
        if (data.prices() != null) {
            data.prices().forEach((size, price) -> {
                if (size != null && price != null) {
                    sorted.put(size, price);
                }
            });
        }
        for (Map.Entry<VehicleSize, BigDecimal> entry : sorted.entrySet()) {
            BigDecimal price = entry.getValue();
            if (price.signum() <= 0 || price.compareTo(MAX_PRICE) > 0) {
                throw new IllegalArgumentException("prices");
            }
            cleanPrices.put(entry.getKey().name(), price.setScale(0, RoundingMode.HALF_UP));
        }
        if (cleanPrices.isEmpty() && data.category().mode() == BookingMode.BOOK) {
            throw new IllegalArgumentException("prices");
        }
        BigDecimal surcharge = null;
        if (data.mobileAvailable()) {
            surcharge = data.mobileSurcharge() == null ? BigDecimal.ZERO : data.mobileSurcharge();
            if (surcharge.signum() < 0 || surcharge.compareTo(MAX_SURCHARGE) > 0
                    || data.category() == ServiceCategory.BODY_PAINT || data.category() == ServiceCategory.WRAP) {
                throw new IllegalArgumentException("mobileSurcharge");
            }
            surcharge = surcharge.setScale(0, RoundingMode.HALF_UP);
        }
        List<Color> cleanColors = new ArrayList<>();
        List<String> cleanFinishes = new ArrayList<>();
        if (data.category() == ServiceCategory.WRAP) {
            Set<String> seen = new LinkedHashSet<>();
            for (Color color : data.colors() == null ? List.<Color>of() : data.colors()) {
                String name = color == null ? null : text(color.name(), 40);
                if (color == null || color.hex() == null || !HEX.matcher(color.hex()).matches() || name == null
                        || !seen.add(color.hex().toUpperCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("colors");
                }
                cleanColors.add(new Color(color.hex().toUpperCase(Locale.ROOT), name));
            }
            if (cleanColors.isEmpty() || cleanColors.size() > MAX_COLORS) {
                throw new IllegalArgumentException("colors");
            }
            Set<WrapFinish> finishSet = new LinkedHashSet<>(data.finishes() == null ? List.of() : data.finishes());
            finishSet.remove(null);
            if (finishSet.isEmpty()) {
                throw new IllegalArgumentException("finishes");
            }
            finishSet.forEach(finish -> cleanFinishes.add(finish.name()));
        } else if (data.colors() != null && !data.colors().isEmpty()
                || data.finishes() != null && !data.finishes().isEmpty()) {
            throw new IllegalArgumentException("colors");
        }
        List<String> cleanInstall = new ArrayList<>();
        if (data.category() == ServiceCategory.INSTALLATION) {
            for (String slug : data.installCategories() == null ? List.<String>of() : data.installCategories()) {
                String clean = slug == null ? null : slug.strip().toLowerCase(Locale.ROOT);
                if (clean == null || !SLUG.matcher(clean).matches()) {
                    throw new IllegalArgumentException("installCategories");
                }
                if (!cleanInstall.contains(clean)) {
                    cleanInstall.add(clean);
                }
            }
            if (cleanInstall.isEmpty() || cleanInstall.size() > 10) {
                throw new IllegalArgumentException("installCategories");
            }
        } else if (data.installCategories() != null && !data.installCategories().isEmpty()) {
            throw new IllegalArgumentException("installCategories");
        }
        if ((data.category() == ServiceCategory.MAINTENANCE) != (data.maintenanceKind() != null)) {
            throw new IllegalArgumentException("maintenanceKind");
        }
        this.maintenanceKind = data.maintenanceKind();
        this.category = data.category();
        this.bookingMode = data.category().mode();
        this.title = cleanTitle;
        this.summary = text(data.summary(), 400);
        this.includes = cleanIncludes;
        this.warranty = text(data.warranty(), 200);
        this.durationMinutes = data.durationMinutes();
        this.prices = cleanPrices;
        this.mobileAvailable = data.mobileAvailable();
        this.mobileSurcharge = surcharge;
        this.colors = cleanColors;
        this.finishes = cleanFinishes;
        this.installCategories = cleanInstall;
        this.sortOrder = Math.max(0, Math.min(data.sortOrder(), 9999));
    }

    public void pause() {
        this.status = ServiceStatus.PAUSED;
    }

    public void activate() {
        this.status = ServiceStatus.ACTIVE;
    }

    public boolean isActive() {
        return status == ServiceStatus.ACTIVE;
    }

    /** Price for a size; empty when the partner does not offer this size. */
    public Optional<BigDecimal> priceFor(VehicleSize size) {
        return size == null ? Optional.empty() : Optional.ofNullable(prices.get(size.name()));
    }

    /** Lowest price of every size, for «desde». */
    public Optional<BigDecimal> fromPrice() {
        return prices.values().stream().min(BigDecimal::compareTo);
    }

    public Map<VehicleSize, BigDecimal> priceTable() {
        Map<VehicleSize, BigDecimal> table = new EnumMap<>(VehicleSize.class);
        prices.forEach((size, price) -> {
            VehicleSize parsed = VehicleSize.parse(size);
            if (parsed != null) {
                table.put(parsed, price);
            }
        });
        return table;
    }

    public boolean offersColor(String hex) {
        return hex != null && colors.stream().anyMatch(color -> color.hex().equalsIgnoreCase(hex));
    }

    public Optional<Color> color(String hex) {
        return colors.stream().filter(color -> hex != null && color.hex().equalsIgnoreCase(hex)).findFirst();
    }

    public boolean offersFinish(WrapFinish finish) {
        return finish != null && finishes.contains(finish.name());
    }

    public boolean installs(String categorySlug) {
        return categorySlug != null && installCategories.contains(categorySlug.toLowerCase(Locale.ROOT));
    }

    static String text(String value, int max) {
        if (value == null) {
            return null;
        }
        String clean = value.replaceAll("[\\p{Cntrl}&&[^\n]]", " ").strip();
        if (clean.isEmpty()) {
            return null;
        }
        return clean.length() > max ? clean.substring(0, max) : clean;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public ServiceCategory getCategory() {
        return category;
    }

    public BookingMode getBookingMode() {
        return bookingMode;
    }

    public String getTitle() {
        return title;
    }

    public String getSummary() {
        return summary;
    }

    public List<String> getIncludes() {
        return List.copyOf(includes);
    }

    public String getWarranty() {
        return warranty;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public boolean isMobileAvailable() {
        return mobileAvailable;
    }

    public BigDecimal getMobileSurcharge() {
        return mobileSurcharge;
    }

    public List<Color> getColors() {
        return List.copyOf(colors);
    }

    public List<WrapFinish> getFinishes() {
        return finishes.stream().map(WrapFinish::valueOf).toList();
    }

    public List<String> getInstallCategories() {
        return List.copyOf(installCategories);
    }

    public MaintenanceKind getMaintenanceKind() {
        return maintenanceKind;
    }

    public ServiceStatus getStatus() {
        return status;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
