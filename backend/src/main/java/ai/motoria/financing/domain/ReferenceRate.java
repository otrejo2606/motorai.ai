package ai.motoria.financing.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The current value of a reference rate, kept by the backoffice (add-comparador-credito D3). The comparison estimates
 * the variable phase of a product with it; the bank applies the value of its own date.
 */
@Entity
@Table(name = "reference_rate", schema = "financing")
public class ReferenceRate extends AuditableEntity {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "code", length = 10)
    private ReferenceRateCode code;

    @Column(name = "rate", nullable = false, precision = 6, scale = 3)
    private BigDecimal rate;

    @Column(name = "as_of", nullable = false)
    private LocalDate asOf;

    @Column(name = "source", length = 200)
    private String source;

    protected ReferenceRate() {
    }

    public ReferenceRate(ReferenceRateCode code, BigDecimal rate, LocalDate asOf, String source) {
        this.code = code;
        update(rate, asOf, source);
    }

    public void update(BigDecimal rate, LocalDate asOf, String source) {
        this.rate = rate;
        this.asOf = asOf;
        this.source = source;
    }

    public ReferenceRateCode getCode() {
        return code;
    }

    public BigDecimal getRate() {
        return rate;
    }

    public LocalDate getAsOf() {
        return asOf;
    }

    public String getSource() {
        return source;
    }
}
