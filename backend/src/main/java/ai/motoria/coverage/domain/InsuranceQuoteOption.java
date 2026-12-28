package ai.motoria.coverage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * One insurer's option of an online quote (design D14): annual and monthly premium, coverages, deductible, the date the
 * price is held until and the summarized conditions. An option is never a policy.
 */
@Entity
@Table(name = "insurance_quote_option", schema = "coverage")
public class InsuranceQuoteOption extends AuditableEntity {

    public static final int MAX_CONDITIONS = 1000;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "quote_id", nullable = false, updatable = false)
    private UUID quoteId;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "insurer_name", nullable = false, length = 120)
    private String insurerName;

    @Column(name = "product_name", length = 120)
    private String productName;

    @Column(name = "annual_premium", nullable = false, precision = 14, scale = 2)
    private BigDecimal annualPremium;

    @Column(name = "monthly_premium", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyPremium;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "coverages", nullable = false, length = 120)
    private String coverages;

    @Column(name = "deductible", nullable = false, length = 200)
    private String deductible;

    @Column(name = "conditions", length = MAX_CONDITIONS)
    private String conditions;

    @Column(name = "valid_until", nullable = false)
    private Instant validUntil;

    @Column(name = "external_option_id", length = 80)
    private String externalOptionId;

    protected InsuranceQuoteOption() {
    }

    /** The data of an option, whoever produced it (simulator, Broker Nexus or the backoffice). */
    public record Data(String insurerName, String productName, BigDecimal annualPremium, BigDecimal monthlyPremium,
                       String currency, Set<InsuranceCoverage> coverages, String deductible, String conditions,
                       Instant validUntil, String externalOptionId) {
    }

    /**
     * @throws IllegalArgumentException when a premium is not positive, the currency is not CRC or USD, there are no
     *                                  coverages or the validity is missing
     */
    public static InsuranceQuoteOption create(UUID quoteId, int position, Data data) {
        Objects.requireNonNull(data, "data");
        if (data.insurerName() == null || data.insurerName().isBlank()) {
            throw new IllegalArgumentException("The insurer is required");
        }
        if (data.annualPremium() == null || data.annualPremium().signum() <= 0
                || data.monthlyPremium() == null || data.monthlyPremium().signum() <= 0) {
            throw new IllegalArgumentException("Premiums must be positive");
        }
        if (!"CRC".equals(data.currency()) && !"USD".equals(data.currency())) {
            throw new IllegalArgumentException("Currency must be CRC or USD");
        }
        if (data.coverages() == null || data.coverages().isEmpty()) {
            throw new IllegalArgumentException("An option needs its coverages");
        }
        if (data.validUntil() == null) {
            throw new IllegalArgumentException("An option needs the date it is valid until");
        }
        if (data.deductible() == null || data.deductible().isBlank()) {
            throw new IllegalArgumentException("An option needs its deductible");
        }
        InsuranceQuoteOption option = new InsuranceQuoteOption();
        option.id = UUID.randomUUID();
        option.quoteId = Objects.requireNonNull(quoteId);
        option.position = position;
        option.insurerName = cut(data.insurerName().strip(), 120);
        option.productName = data.productName() == null || data.productName().isBlank() ? null
                : cut(data.productName().strip(), 120);
        option.annualPremium = data.annualPremium();
        option.monthlyPremium = data.monthlyPremium();
        option.currency = data.currency();
        option.coverages = InsuranceCoverage.format(data.coverages());
        option.deductible = cut(data.deductible().strip(), 200);
        option.conditions = data.conditions() == null || data.conditions().isBlank() ? null
                : cut(data.conditions().strip(), MAX_CONDITIONS);
        option.validUntil = data.validUntil();
        option.externalOptionId = data.externalOptionId() == null || data.externalOptionId().isBlank() ? null
                : cut(data.externalOptionId().strip(), 80);
        return option;
    }

    private static String cut(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    public boolean isValidAt(Instant at) {
        return validUntil.isAfter(at);
    }

    public UUID getId() {
        return id;
    }

    public UUID getQuoteId() {
        return quoteId;
    }

    public int getPosition() {
        return position;
    }

    public String getInsurerName() {
        return insurerName;
    }

    public String getProductName() {
        return productName;
    }

    public BigDecimal getAnnualPremium() {
        return annualPremium;
    }

    public BigDecimal getMonthlyPremium() {
        return monthlyPremium;
    }

    public String getCurrency() {
        return currency;
    }

    public Set<InsuranceCoverage> getCoverages() {
        return InsuranceCoverage.parse(coverages);
    }

    public String getDeductible() {
        return deductible;
    }

    public String getConditions() {
        return conditions;
    }

    public Instant getValidUntil() {
        return validUntil;
    }

    public String getExternalOptionId() {
        return externalOptionId;
    }
}
