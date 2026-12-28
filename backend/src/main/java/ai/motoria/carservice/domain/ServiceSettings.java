package ai.motoria.carservice.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Parameters of «Servicios para su carro» the ADMIN changes from the backoffice (one row, design D6): Motoria's
 * commission per category, the time partners have to answer a quote, the radius and number of body shops a request
 * goes to, the discount of «Detailing antes de las fotos» for sellers with a published listing, and the informative
 * text about window tint with its source. That text is empty by default: Motoria does not state legal limits.
 */
@Entity
@Table(name = "settings", schema = "servicios")
public class ServiceSettings extends AuditableEntity {

    public static final short ID = 1;
    public static final BigDecimal MAX_COMMISSION = new BigDecimal("50");
    public static final BigDecimal MAX_SELLER_DISCOUNT = new BigDecimal("25");

    @Id
    private short id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "commission_pct", nullable = false, columnDefinition = "jsonb")
    private Map<String, BigDecimal> commissionPct = new LinkedHashMap<>();

    @Column(name = "default_commission_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal defaultCommissionPct;

    @Column(name = "quote_response_hours", nullable = false)
    private int quoteResponseHours;

    @Column(name = "quote_radius_km", nullable = false)
    private int quoteRadiusKm;

    @Column(name = "quote_max_partners", nullable = false)
    private int quoteMaxPartners;

    @Column(name = "seller_discount_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal sellerDiscountPct;

    @Column(name = "tint_info_text", length = 600)
    private String tintInfoText;

    @Column(name = "tint_info_source", length = 300)
    private String tintInfoSource;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public record Data(Map<ServiceCategory, BigDecimal> commissionPct, BigDecimal defaultCommissionPct,
                       int quoteResponseHours, int quoteRadiusKm, int quoteMaxPartners, BigDecimal sellerDiscountPct,
                       String tintInfoText, String tintInfoSource) {
    }

    protected ServiceSettings() {
    }

    /** Defaults when the row is missing (tests, a database before V112 data). */
    public static ServiceSettings defaults() {
        ServiceSettings settings = new ServiceSettings();
        settings.id = ID;
        settings.defaultCommissionPct = new BigDecimal("12.00");
        settings.quoteResponseHours = 24;
        settings.quoteRadiusKm = 40;
        settings.quoteMaxPartners = 5;
        settings.sellerDiscountPct = new BigDecimal("10.00");
        return settings;
    }

    /** @throws IllegalArgumentException with the name of the invalid field */
    public void update(Data data) {
        Map<String, BigDecimal> rates = new LinkedHashMap<>();
        if (data.commissionPct() != null) {
            Map<ServiceCategory, BigDecimal> sorted = new EnumMap<>(ServiceCategory.class);
            data.commissionPct().forEach((category, pct) -> {
                if (category != null && pct != null) {
                    sorted.put(category, pct);
                }
            });
            for (Map.Entry<ServiceCategory, BigDecimal> entry : sorted.entrySet()) {
                if (entry.getValue().signum() < 0 || entry.getValue().compareTo(MAX_COMMISSION) > 0) {
                    throw new IllegalArgumentException("commissionPct");
                }
                rates.put(entry.getKey().name(), entry.getValue().setScale(2, RoundingMode.HALF_UP));
            }
        }
        if (data.defaultCommissionPct() == null || data.defaultCommissionPct().signum() < 0
                || data.defaultCommissionPct().compareTo(MAX_COMMISSION) > 0) {
            throw new IllegalArgumentException("defaultCommissionPct");
        }
        if (data.quoteResponseHours() < 1 || data.quoteResponseHours() > 168) {
            throw new IllegalArgumentException("quoteResponseHours");
        }
        if (data.quoteRadiusKm() < 1 || data.quoteRadiusKm() > 300) {
            throw new IllegalArgumentException("quoteRadiusKm");
        }
        if (data.quoteMaxPartners() < 1 || data.quoteMaxPartners() > 10) {
            throw new IllegalArgumentException("quoteMaxPartners");
        }
        if (data.sellerDiscountPct() == null || data.sellerDiscountPct().signum() < 0
                || data.sellerDiscountPct().compareTo(MAX_SELLER_DISCOUNT) > 0) {
            throw new IllegalArgumentException("sellerDiscountPct");
        }
        String text = CarService.text(data.tintInfoText(), 600);
        String source = CarService.text(data.tintInfoSource(), 300);
        if (text != null && source == null) {
            // An informative text about tint is only shown with its official source.
            throw new IllegalArgumentException("tintInfoSource");
        }
        this.commissionPct = rates;
        this.defaultCommissionPct = data.defaultCommissionPct().setScale(2, RoundingMode.HALF_UP);
        this.quoteResponseHours = data.quoteResponseHours();
        this.quoteRadiusKm = data.quoteRadiusKm();
        this.quoteMaxPartners = data.quoteMaxPartners();
        this.sellerDiscountPct = data.sellerDiscountPct().setScale(2, RoundingMode.HALF_UP);
        this.tintInfoText = text;
        this.tintInfoSource = source;
    }

    public BigDecimal commissionFor(ServiceCategory category) {
        BigDecimal rate = category == null ? null : commissionPct.get(category.name());
        return rate != null ? rate : defaultCommissionPct;
    }

    public Map<String, BigDecimal> getCommissionPct() {
        return Map.copyOf(commissionPct);
    }

    public BigDecimal getDefaultCommissionPct() {
        return defaultCommissionPct;
    }

    public int getQuoteResponseHours() {
        return quoteResponseHours;
    }

    public int getQuoteRadiusKm() {
        return quoteRadiusKm;
    }

    public int getQuoteMaxPartners() {
        return quoteMaxPartners;
    }

    public BigDecimal getSellerDiscountPct() {
        return sellerDiscountPct;
    }

    public String getTintInfoText() {
        return tintInfoText;
    }

    public String getTintInfoSource() {
        return tintInfoSource;
    }
}
