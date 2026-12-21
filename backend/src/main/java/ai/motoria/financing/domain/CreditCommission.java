package ai.motoria.financing.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Objects;
import java.util.UUID;

/**
 * What a bank owes Motoria for one request (add-estudio-crediticio D12), in USD, accrued at acceptance or at
 * formalization. It keeps the base, the exchange rate and the percentage used, so the settlement can be explained line
 * by line. It belongs to the settlement of the month it was accrued in.
 */
@Entity
@Table(name = "credit_commission", schema = "financing")
public class CreditCommission extends AuditableEntity {

    /** Base of a disbursement fee: the amount in the loan currency, its USD value and the rate used. */
    public record Base(BigDecimal amount, String currency, BigDecimal usd, BigDecimal exchangeRate) {
    }

    @Id
    private UUID id;

    @Column(name = "application_id", nullable = false, updatable = false)
    private UUID applicationId;

    @Column(name = "bank_id", nullable = false, updatable = false)
    private UUID bankId;

    @Column(name = "agreement_id", nullable = false, updatable = false)
    private UUID agreementId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20, updatable = false)
    private CommissionKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 20, updatable = false)
    private RemunerationMode mode;

    @Column(name = "base_amount", precision = 14, scale = 2)
    private BigDecimal baseAmount;

    @Column(name = "base_currency", length = 3)
    private String baseCurrency;

    @Column(name = "base_usd", precision = 14, scale = 2)
    private BigDecimal baseUsd;

    @Column(name = "exchange_rate", precision = 10, scale = 2)
    private BigDecimal exchangeRate;

    @Column(name = "rate_pct", precision = 6, scale = 4)
    private BigDecimal ratePct;

    @Column(name = "gross_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal grossAmount;

    @Column(name = "advance_deducted", nullable = false, precision = 12, scale = 2)
    private BigDecimal advanceDeducted;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "accrued_at", nullable = false)
    private Instant accruedAt;

    @Column(name = "period", nullable = false, length = 7)
    private String period;

    @Column(name = "settlement_id")
    private UUID settlementId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected CreditCommission() {
    }

    public static CreditCommission accrue(CreditApplication application, BankAgreement agreement,
                                          CommissionCalculator.Accrual accrual, Base base, Instant at) {
        CreditCommission commission = new CreditCommission();
        commission.id = UUID.randomUUID();
        commission.applicationId = application.getId();
        commission.bankId = application.getBankId();
        commission.agreementId = agreement.getId();
        commission.kind = Objects.requireNonNull(accrual.kind());
        commission.mode = agreement.getMode();
        if (base != null) {
            commission.baseAmount = base.amount();
            commission.baseCurrency = base.currency();
            commission.baseUsd = base.usd();
            commission.exchangeRate = base.exchangeRate();
        }
        commission.ratePct = accrual.ratePct();
        commission.grossAmount = accrual.gross();
        commission.advanceDeducted = accrual.advanceDeducted();
        commission.amount = accrual.amount();
        commission.currency = "USD";
        commission.accruedAt = at;
        commission.period = periodOf(at);
        return commission;
    }

    public static String periodOf(Instant at) {
        return YearMonth.from(at.atZone(BankAgreement.ZONE)).toString();
    }

    public void settle(UUID settlementId) {
        if (this.settlementId != null && !this.settlementId.equals(settlementId)) {
            throw new IllegalStateException("The commission is already in another settlement");
        }
        this.settlementId = settlementId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public UUID getBankId() {
        return bankId;
    }

    public UUID getAgreementId() {
        return agreementId;
    }

    public CommissionKind getKind() {
        return kind;
    }

    public RemunerationMode getMode() {
        return mode;
    }

    public BigDecimal getBaseAmount() {
        return baseAmount;
    }

    public String getBaseCurrency() {
        return baseCurrency;
    }

    public BigDecimal getBaseUsd() {
        return baseUsd;
    }

    public BigDecimal getExchangeRate() {
        return exchangeRate;
    }

    public BigDecimal getRatePct() {
        return ratePct;
    }

    public BigDecimal getGrossAmount() {
        return grossAmount;
    }

    public BigDecimal getAdvanceDeducted() {
        return advanceDeducted;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getAccruedAt() {
        return accruedAt;
    }

    public String getPeriod() {
        return period;
    }

    public UUID getSettlementId() {
        return settlementId;
    }
}
