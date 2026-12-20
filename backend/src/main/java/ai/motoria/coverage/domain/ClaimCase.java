package ai.motoria.coverage.domain;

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
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A claim on an active warranty (add-respaldo-aliados, design D4): number «MOT-A-XXXXX», the warranty, description,
 * photos and mileage. Motoria guarantees the service (receive, validate, follow up, measure the target times), not the
 * payment: the provider decides and pays the workshop. Every rejection carries the written reason and the clause; the
 * buyer can ask for one review.
 */
@Entity
@Table(name = "claim_case", schema = "coverage")
public class ClaimCase extends AuditableEntity {

    public static final int MAX_TEXT = 2000;
    public static final int MAX_NOTE = 1000;
    public static final int MAX_PHOTOS = 6;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "code", nullable = false, length = 11, updatable = false)
    private String code;

    @Column(name = "contract_id", nullable = false, updatable = false)
    private UUID contractId;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "component", nullable = false, length = 20)
    private ClaimComponent component;

    @Column(name = "description", nullable = false, length = MAX_TEXT)
    private String description;

    @Column(name = "mileage", nullable = false)
    private int mileage;

    @Column(name = "photo_ids", length = 400)
    private String photoIds;

    @Column(name = "coverage_warnings", length = 300)
    private String coverageWarnings;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 25)
    private ClaimStatus status;

    @Column(name = "preexisting", nullable = false)
    private boolean preexisting;

    @Column(name = "preexisting_note", length = MAX_NOTE)
    private String preexistingNote;

    @Column(name = "decision_note", length = MAX_NOTE)
    private String decisionNote;

    @Column(name = "decision_clause", length = 200)
    private String decisionClause;

    @Column(name = "authorized_amount", precision = 12, scale = 2)
    private BigDecimal authorizedAmount;

    @Column(name = "deductible", precision = 12, scale = 2)
    private BigDecimal deductible;

    @Column(name = "workshop", length = 160)
    private String workshop;

    @Column(name = "review_requested_at")
    private Instant reviewRequestedAt;

    @Column(name = "status_since", nullable = false)
    private Instant statusSince;

    @Column(name = "status_due_at")
    private Instant statusDueAt;

    @Column(name = "overdue", nullable = false)
    private boolean overdue;

    @Column(name = "escalated_at")
    private Instant escalatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected ClaimCase() {
    }

    /**
     * Opens the case on an active warranty. The preexisting flag comes from the failures the sale inspection recorded.
     */
    public static ClaimCase report(String code, Contract contract, UUID buyerId, ClaimComponent component,
                                   String description, int mileage, List<UUID> photos, Instant now, ClaimSla sla) {
        if (contract == null || contract.getProduct() != CoverageProduct.WARRANTY || !contract.coversAt(now)) {
            throw new IllegalStateException("A claim needs an active warranty");
        }
        if (!contract.belongsTo(buyerId)) {
            throw new IllegalStateException("The warranty belongs to someone else");
        }
        String text = description == null ? "" : description.strip();
        if (text.length() < 10) {
            throw new IllegalArgumentException("Describe the failure");
        }
        if (mileage < 0) {
            throw new IllegalArgumentException("Invalid mileage");
        }
        if (photos != null && photos.size() > MAX_PHOTOS) {
            throw new IllegalArgumentException("Too many photos");
        }
        ClaimCase claim = new ClaimCase();
        claim.id = UUID.randomUUID();
        claim.code = Objects.requireNonNull(code);
        claim.contractId = contract.getId();
        claim.buyerId = buyerId;
        claim.component = Objects.requireNonNull(component);
        claim.description = text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
        claim.mileage = mileage;
        claim.photoIds = photos == null || photos.isEmpty() ? null
                : String.join(",", photos.stream().map(UUID::toString).toList());
        List<String> warnings = contract.check(component, mileage, now);
        claim.coverageWarnings = warnings.isEmpty() ? null : String.join(",", warnings);
        claim.preexisting = PreexistingPolicy.isPreexisting(contract.getRecordedFailures(), component);
        claim.status = ClaimStatus.REPORTED;
        claim.enter(ClaimStatus.REPORTED, now, sla);
        return claim;
    }

    /** What the operator (or the provider through the operator in the pilot) records with a move. */
    public record Decision(String note, String clause, BigDecimal authorizedAmount, BigDecimal deductible,
                           String workshop, String preexistingAuthorization) {

        public static final Decision NONE = new Decision(null, null, null, null, null, null);
    }

    public void move(ClaimStatus to, Decision decision, Instant now, ClaimSla sla) {
        Decision data = decision == null ? Decision.NONE : decision;
        if (!status.canMoveTo(to)) {
            throw new IllegalStateException("A claim cannot go from " + status + " to " + to);
        }
        if (to == ClaimStatus.REJECTED && (blank(data.note()) || blank(data.clause()))) {
            throw new IllegalStateException("A rejection needs the provider's written reason and the clause applied");
        }
        if ((to == ClaimStatus.AUTHORIZED || to == ClaimStatus.PARTIALLY_AUTHORIZED) && preexisting) {
            if (blank(data.preexistingAuthorization()) && blank(preexistingNote)) {
                throw new IllegalStateException("A preexisting failure goes on only with the provider's written authorization");
            }
        }
        if (to == ClaimStatus.PARTIALLY_AUTHORIZED && blank(data.note())) {
            throw new IllegalStateException("A partial authorization needs the provider's note");
        }
        if (!blank(data.preexistingAuthorization())) {
            preexistingNote = cut(data.preexistingAuthorization(), MAX_NOTE);
        }
        if (to.isDecision() || !blank(data.note())) {
            decisionNote = blank(data.note()) ? decisionNote : cut(data.note(), MAX_NOTE);
        }
        if (!blank(data.clause())) {
            decisionClause = cut(data.clause(), 200);
        }
        if (data.authorizedAmount() != null) {
            authorizedAmount = data.authorizedAmount();
        }
        if (data.deductible() != null) {
            deductible = data.deductible();
        }
        if (!blank(data.workshop())) {
            workshop = cut(data.workshop(), 160);
        }
        status = to;
        enter(to, now, sla);
        if (to == ClaimStatus.CLOSED) {
            closedAt = now;
        }
    }

    /** The buyer asks, once, for a review of a rejection: the case goes back to human review. */
    public void requestReview(Instant now, ClaimSla sla) {
        if (status != ClaimStatus.REJECTED) {
            throw new IllegalStateException("Only a rejected claim can be reviewed");
        }
        if (reviewRequestedAt != null) {
            throw new IllegalStateException("The review was already requested");
        }
        reviewRequestedAt = now;
        status = ClaimStatus.IN_REVIEW;
        enter(ClaimStatus.IN_REVIEW, now, sla);
    }

    /** Past the target of its status and not yet flagged: flags it and returns true (the job escalates once). */
    public boolean markOverdueIfLate(Instant now) {
        if (overdue || !isLate(now)) {
            return false;
        }
        overdue = true;
        escalatedAt = now;
        return true;
    }

    public boolean isLate(Instant now) {
        return status.isOpen() && statusDueAt != null && now.isAfter(statusDueAt);
    }

    public boolean reviewAvailable() {
        return status == ClaimStatus.REJECTED && reviewRequestedAt == null;
    }

    private void enter(ClaimStatus to, Instant now, ClaimSla sla) {
        statusSince = now;
        statusDueAt = sla == null ? null : sla.dueAt(to, now);
        overdue = false;
        escalatedAt = null;
    }

    public boolean belongsTo(UUID userId) {
        return buyerId.equals(userId);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String cut(String value, int max) {
        String clean = value.strip();
        return clean.length() > max ? clean.substring(0, max) : clean;
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public UUID getContractId() {
        return contractId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public ClaimComponent getComponent() {
        return component;
    }

    public String getDescription() {
        return description;
    }

    public int getMileage() {
        return mileage;
    }

    public List<UUID> photoIds() {
        return photoIds == null ? List.of() : java.util.Arrays.stream(photoIds.split(",")).map(UUID::fromString).toList();
    }

    public List<String> coverageWarnings() {
        return coverageWarnings == null ? List.of() : List.of(coverageWarnings.split(","));
    }

    public ClaimStatus getStatus() {
        return status;
    }

    public boolean isPreexisting() {
        return preexisting;
    }

    public String getPreexistingNote() {
        return preexistingNote;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public String getDecisionClause() {
        return decisionClause;
    }

    public BigDecimal getAuthorizedAmount() {
        return authorizedAmount;
    }

    public BigDecimal getDeductible() {
        return deductible;
    }

    public String getWorkshop() {
        return workshop;
    }

    public Instant getReviewRequestedAt() {
        return reviewRequestedAt;
    }

    public Instant getStatusSince() {
        return statusSince;
    }

    public Instant getStatusDueAt() {
        return statusDueAt;
    }

    public boolean isOverdue() {
        return overdue;
    }

    public Instant getEscalatedAt() {
        return escalatedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }
}
