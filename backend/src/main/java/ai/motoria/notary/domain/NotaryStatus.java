package ai.motoria.notary.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Life cycle of an allied notary application (add-inscripcion-notarios, design D2).
 * DRAFT (saved by the applicant), PENDING (waiting for the ADMIN), CHANGES_REQUESTED (the ADMIN asked for corrections),
 * ACTIVE (approved), REJECTED (with reason; the applicant may correct and submit again) and SUSPENDED (with reason;
 * an ADMIN may reinstate it).
 */
public enum NotaryStatus {
    DRAFT,
    PENDING,
    CHANGES_REQUESTED,
    ACTIVE,
    REJECTED,
    SUSPENDED;

    /** Statuses that hold the bar card and the DNN code (partial unique indexes of V12, design D4). */
    public static final Set<NotaryStatus> HOLDS_NUMBERS = EnumSet.of(PENDING, CHANGES_REQUESTED, ACTIVE, SUSPENDED);

    /** The applicant may edit data and documents; PENDING is locked while the ADMIN reviews it. */
    public boolean isEditableByApplicant() {
        return this != PENDING;
    }

    public boolean canBeSubmitted() {
        return this == DRAFT || this == CHANGES_REQUESTED || this == REJECTED;
    }

    /** Approved at least once: identity and registration numbers can no longer be changed by the applicant. */
    public boolean isApproved() {
        return this == ACTIVE || this == SUSPENDED;
    }

    /** The ADMIN may verify credentials and review documents. */
    public boolean isReviewable() {
        return this == PENDING || this == ACTIVE || this == SUSPENDED;
    }
}
