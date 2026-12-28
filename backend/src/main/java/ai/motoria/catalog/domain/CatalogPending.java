package ai.motoria.catalog.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Name of a make, model or version that did not match the catalog (V41 catalog.pending, design D5). One row per level
 * and proposed code; the listings that carry it are the rows of {@link CatalogPendingListing}. An ADMIN approves it
 * (a new catalog entry), maps it to an existing code (an alias the matching reads next time) or rejects it. A pending
 * name never blocks the publication of a listing.
 */
@Entity
@Table(name = "pending", schema = "catalog")
public class CatalogPending extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "level", nullable = false, length = 10)
    private CatalogEnums.PendingLevel level;

    @Column(name = "proposed_code", nullable = false, length = 160)
    private String proposedCode;

    @Column(name = "parent_code", length = 120)
    private String parentCode;

    @Column(name = "raw_text", nullable = false, length = 120)
    private String rawText;

    @Column(name = "model_year")
    private Integer modelYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin", nullable = false, length = 10)
    private CatalogEnums.PendingOrigin origin;

    @Column(name = "suggested_code", length = 160)
    private String suggestedCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private CatalogEnums.PendingStatus status;

    @Column(name = "resolved_code", length = 160)
    private String resolvedCode;

    @Column(name = "decided_by", length = 255)
    private String decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    protected CatalogPending() {
    }

    /**
     * New pending name. A model needs the code of its make and a version the code of its model (CHECK
     * pending_parent_ck); the raw text is cut to the column size.
     */
    public static CatalogPending open(CatalogEnums.PendingLevel level, String proposedCode, String parentCode,
                                      String rawText, Integer modelYear, CatalogEnums.PendingOrigin origin,
                                      String suggestedCode) {
        Objects.requireNonNull(level);
        if ((level == CatalogEnums.PendingLevel.MAKE) != (parentCode == null)) {
            throw new IllegalArgumentException("Only a make pending has no parent code");
        }
        CatalogPending pending = new CatalogPending();
        pending.id = UUID.randomUUID();
        pending.level = level;
        pending.proposedCode = Objects.requireNonNull(proposedCode);
        pending.parentCode = parentCode;
        String text = Objects.requireNonNull(rawText).trim();
        pending.rawText = text.length() > 120 ? text.substring(0, 120) : text;
        pending.modelYear = modelYear;
        pending.origin = Objects.requireNonNull(origin);
        pending.suggestedCode = suggestedCode;
        pending.status = CatalogEnums.PendingStatus.PENDING;
        return pending;
    }

    /**
     * Records the decision of the ADMIN.
     *
     * @throws IllegalStateException when the name was already decided
     */
    public void decide(CatalogEnums.PendingStatus decision, String resolvedCode, String by, Instant at, String note) {
        if (status != CatalogEnums.PendingStatus.PENDING) {
            throw new IllegalStateException("The pending name was already decided: " + status);
        }
        if (decision == CatalogEnums.PendingStatus.PENDING) {
            throw new IllegalArgumentException("A decision cannot be PENDING");
        }
        boolean needsCode = decision != CatalogEnums.PendingStatus.REJECTED;
        if (needsCode != (resolvedCode != null)) {
            throw new IllegalArgumentException("APPROVED and MAPPED need the resolved code, REJECTED has none");
        }
        this.status = decision;
        this.resolvedCode = resolvedCode;
        this.decidedBy = Objects.requireNonNull(by);
        this.decidedAt = Objects.requireNonNull(at);
        this.decisionNote = note;
    }

    public boolean isAlias() {
        return status == CatalogEnums.PendingStatus.APPROVED || status == CatalogEnums.PendingStatus.MAPPED;
    }

    public UUID getId() {
        return id;
    }

    public CatalogEnums.PendingLevel getLevel() {
        return level;
    }

    public String getProposedCode() {
        return proposedCode;
    }

    public String getParentCode() {
        return parentCode;
    }

    public String getRawText() {
        return rawText;
    }

    public Integer getModelYear() {
        return modelYear;
    }

    public CatalogEnums.PendingOrigin getOrigin() {
        return origin;
    }

    public String getSuggestedCode() {
        return suggestedCode;
    }

    public CatalogEnums.PendingStatus getStatus() {
        return status;
    }

    public String getResolvedCode() {
        return resolvedCode;
    }

    public String getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecisionNote() {
        return decisionNote;
    }
}
