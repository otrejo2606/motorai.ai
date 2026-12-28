package ai.motoria.omniabrain.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * What Motoria keeps of an agency contract in OmniaBrain (design D2): the reference, status, plan, limits and period.
 * The contract itself (prices, renewals, invoices) lives only in OmniaBrain.
 */
@Entity
@Table(name = "agency_contract", schema = "integration")
public class AgencyContract extends AuditableEntity {

    @Id
    @Column(name = "dealer_id", nullable = false)
    private UUID dealerId;

    @Column(name = "contract_ref", nullable = false, length = 120)
    private String contractRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private AgencyContractStatus status;

    @Column(name = "plan", length = 60)
    private String plan;

    @Column(name = "max_listings")
    private Integer maxListings;

    @Column(name = "limits_json", length = 2000)
    private String limitsJson;

    @Column(name = "period_end")
    private Instant periodEnd;

    @Column(name = "last_event_at")
    private Instant lastEventAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12)
    private ContractSource source;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected AgencyContract() {
    }

    /** Data of a contract change. {@code occurredAt}: when it happened in OmniaBrain (orders out-of-order events). */
    public record Change(String contractRef, AgencyContractStatus status, String plan, Integer maxListings,
                         String limitsJson, Instant periodEnd, Instant occurredAt, ContractSource source) {
    }

    public static AgencyContract first(UUID dealerId, Change change) {
        AgencyContract contract = new AgencyContract();
        contract.dealerId = Objects.requireNonNull(dealerId);
        contract.apply(change);
        return contract;
    }

    /** Whether the change may be applied: rejects an invalid transition. */
    public static void validate(AgencyContract current, Change change) {
        if (change.contractRef() == null || change.contractRef().isBlank()) {
            throw new IllegalArgumentException("A contract reference is required");
        }
        if (change.status() == null) {
            throw new IllegalArgumentException("A contract status is required");
        }
        if (change.maxListings() != null && change.maxListings() < 0) {
            throw new IllegalArgumentException("The listing limit cannot be negative");
        }
        if (current == null) {
            return;
        }
        boolean sameContract = current.contractRef.equals(change.contractRef().strip());
        if (current.status == AgencyContractStatus.ENDED && sameContract
                && change.status() != AgencyContractStatus.ENDED) {
            throw new IllegalStateException("An ended contract cannot become " + change.status()
                    + "; a new contract is needed");
        }
        if (!sameContract && change.status() != AgencyContractStatus.ACTIVE
                && current.status != AgencyContractStatus.ENDED) {
            // Another contract while the current one is running: only its activation replaces it.
            throw new IllegalStateException("Contract " + change.contractRef() + " is not the agency's current contract");
        }
    }

    /** @return false when the change is older than the last one applied (out of order); nothing changes then */
    public boolean update(Change change) {
        validate(this, change);
        if (lastEventAt != null && change.occurredAt() != null && change.occurredAt().isBefore(lastEventAt)) {
            return false;
        }
        apply(change);
        return true;
    }

    private void apply(Change change) {
        this.contractRef = change.contractRef().strip();
        this.status = change.status();
        this.plan = change.plan() == null || change.plan().isBlank() ? null : limit(change.plan().strip(), 60);
        this.maxListings = change.maxListings();
        this.limitsJson = change.limitsJson() == null ? null : limit(change.limitsJson(), 2000);
        this.periodEnd = change.periodEnd();
        this.lastEventAt = change.occurredAt();
        this.source = change.source();
    }

    private static String limit(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    public UUID getDealerId() {
        return dealerId;
    }

    public String getContractRef() {
        return contractRef;
    }

    public AgencyContractStatus getStatus() {
        return status;
    }

    public String getPlan() {
        return plan;
    }

    public Integer getMaxListings() {
        return maxListings;
    }

    public String getLimitsJson() {
        return limitsJson;
    }

    public Instant getPeriodEnd() {
        return periodEnd;
    }

    public Instant getLastEventAt() {
        return lastEventAt;
    }

    public ContractSource getSource() {
        return source;
    }
}
