package ai.motoria.financing.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A version of the transfer tariff with its validity and its source (add-comparador-credito D4), kept by the
 * backoffice. The estimate uses the latest one already in force.
 */
@Entity
@Table(name = "transfer_tariff", schema = "financing")
public class TransferTariffVersion extends AuditableEntity {

    @Id
    private UUID id;

    @Column(name = "valid_from", nullable = false, unique = true)
    private LocalDate validFrom;

    @Column(name = "source", nullable = false, length = 500)
    private String source;

    @Column(name = "brackets", nullable = false, length = 500)
    private String brackets;

    @Column(name = "min_fee", nullable = false, precision = 14, scale = 2)
    private BigDecimal minFee;

    @Column(name = "vat_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal vatPct;

    @Column(name = "transfer_tax_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal transferTaxPct;

    @Column(name = "registry_pct", nullable = false, precision = 5, scale = 3)
    private BigDecimal registryPct;

    @Column(name = "registry_fixed", nullable = false, precision = 14, scale = 2)
    private BigDecimal registryFixed;

    @Column(name = "stamps_fixed", nullable = false, precision = 14, scale = 2)
    private BigDecimal stampsFixed;

    @Column(name = "notes", length = 1000)
    private String notes;

    protected TransferTariffVersion() {
    }

    public static TransferTariffVersion of(TransferTariff tariff, String notes) {
        TransferTariffVersion version = new TransferTariffVersion();
        version.id = UUID.randomUUID();
        version.update(tariff, notes);
        return version;
    }

    public void update(TransferTariff tariff, String notes) {
        this.validFrom = tariff.validFrom();
        this.source = tariff.source();
        this.brackets = TransferTariff.format(tariff.brackets());
        this.minFee = tariff.minFee();
        this.vatPct = tariff.vatPct();
        this.transferTaxPct = tariff.transferTaxPct();
        this.registryPct = tariff.registryPct();
        this.registryFixed = tariff.registryFixed();
        this.stampsFixed = tariff.stampsFixed();
        this.notes = notes;
    }

    public TransferTariff tariff() {
        return new TransferTariff(validFrom, source, TransferTariff.parse(brackets), minFee, vatPct, transferTaxPct,
                registryPct, registryFixed, stampsFixed);
    }

    public UUID getId() {
        return id;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public String getNotes() {
        return notes;
    }
}
