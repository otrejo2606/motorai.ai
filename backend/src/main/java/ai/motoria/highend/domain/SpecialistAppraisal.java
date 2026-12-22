package ai.motoria.highend.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * «Valoración por especialista» of a collection vehicle (add-gama-alta-coleccion): classics have too few comparable
 * cars for an automatic fair price, so an allied workshop specialized in classics values it (amount and market range)
 * by originality, condition and documents. Registered by the backoffice (or by the partner); the newest one is shown.
 */
@Entity
@Table(name = "specialist_appraisal", schema = "highend")
public class SpecialistAppraisal extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "range_min", nullable = false, precision = 18, scale = 2)
    private BigDecimal rangeMin;

    @Column(name = "range_max", nullable = false, precision = 18, scale = 2)
    private BigDecimal rangeMax;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "appraised_on", nullable = false)
    private LocalDate appraisedOn;

    @Column(name = "partner_id")
    private UUID partnerId;

    @Column(name = "partner_name", nullable = false, length = 160)
    private String partnerName;

    @Column(name = "notes", length = 1000)
    private String notes;

    protected SpecialistAppraisal() {
    }

    public static SpecialistAppraisal record(UUID listingId, BigDecimal amount, BigDecimal rangeMin,
                                             BigDecimal rangeMax, String currency, LocalDate appraisedOn,
                                             UUID partnerId, String partnerName, String notes) {
        if (rangeMin.compareTo(rangeMax) > 0 || amount.compareTo(rangeMin) < 0 || amount.compareTo(rangeMax) > 0) {
            throw new IllegalArgumentException("The amount must be inside the market range");
        }
        SpecialistAppraisal appraisal = new SpecialistAppraisal();
        appraisal.id = UUID.randomUUID();
        appraisal.listingId = listingId;
        appraisal.amount = amount;
        appraisal.rangeMin = rangeMin;
        appraisal.rangeMax = rangeMax;
        appraisal.currency = currency;
        appraisal.appraisedOn = appraisedOn;
        appraisal.partnerId = partnerId;
        appraisal.partnerName = partnerName.strip();
        appraisal.notes = notes == null || notes.isBlank() ? null : notes.strip();
        return appraisal;
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getRangeMin() {
        return rangeMin;
    }

    public BigDecimal getRangeMax() {
        return rangeMax;
    }

    public String getCurrency() {
        return currency;
    }

    public LocalDate getAppraisedOn() {
        return appraisedOn;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public String getPartnerName() {
        return partnerName;
    }

    public String getNotes() {
        return notes;
    }
}
