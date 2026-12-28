package ai.motoria.notary.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Life cycle of a vehicle transfer done by an allied notary (add-citas-y-compraventa, design D7). Motoria is not a
 * notary: it only coordinates; the deed and the registration are the notary's work.
 * <pre>
 * REQUESTED → NOTARY_ASSIGNED → DOCUMENTS_PENDING ⇄ SCHEDULED → SIGNED → REGISTERED
 * any state before SIGNED → CANCELLED
 * </pre>
 * The backoffice may reassign the notary before SIGNED; reassigning goes back to NOTARY_ASSIGNED.
 * <p>
 * add-modulo-notarios adds the notarial file (expediente) between those states, without removing any:
 * <pre>
 * NOTARY_ASSIGNED / DOCUMENTS_PENDING → DRAFTING → PARTIES_REVIEW → FEES_PENDING → SCHEDULED → SIGNED
 *     → PRESENTED ⇄ DEFECTIVE → REGISTERED
 * </pre>
 * The new moves are made by the dedicated actions of the file ({@code TransferRequest#startDrafting},
 * {@code #sendForReview}, {@code #partiesAccepted}, {@code #feesSettled}, {@code #presentToRegistry} …); the generic
 * {@link #notaryMoves()} keeps only the move to DOCUMENTS_PENDING of add-citas-y-compraventa.
 */
public enum TransferStatus {
    REQUESTED,
    NOTARY_ASSIGNED,
    DOCUMENTS_PENDING,
    /** The notary prepares the draft of the deed (add-modulo-notarios). */
    DRAFTING,
    /** A version of the draft was sent to the parties, who accept it with a one-time code or ask for changes. */
    PARTIES_REVIEW,
    /** Both parties accepted the current version; the expenses of the transfer are to be paid. */
    FEES_PENDING,
    SCHEDULED,
    SIGNED,
    /** The notary presented the testimony of the deed to the Registro Nacional. */
    PRESENTED,
    /** The Registro marked defects to correct (subsanación); presenting again goes back to PRESENTED. */
    DEFECTIVE,
    REGISTERED,
    CANCELLED;

    /** States in which the backoffice may assign or reassign a notary and anyone may cancel. */
    public static final Set<TransferStatus> BEFORE_SIGNATURE =
            EnumSet.of(REQUESTED, NOTARY_ASSIGNED, DOCUMENTS_PENDING, DRAFTING, PARTIES_REVIEW, FEES_PENDING, SCHEDULED);

    /** States the backoffice tray shows by default: still to be worked. */
    public static final Set<TransferStatus> OPEN = EnumSet.of(REQUESTED, NOTARY_ASSIGNED, DOCUMENTS_PENDING, DRAFTING,
            PARTIES_REVIEW, FEES_PENDING, SCHEDULED, SIGNED, PRESENTED, DEFECTIVE);

    /** States in which the notary may publish a new version of the draft (before the expenses are paid). */
    public static final Set<TransferStatus> DRAFT_EDITABLE =
            EnumSet.of(NOTARY_ASSIGNED, DOCUMENTS_PENDING, DRAFTING, PARTIES_REVIEW, FEES_PENDING);

    /**
     * Generic moves the assigned notary may make. Only «documents pending»: scheduling, signing and the Registry go
     * through the steps of the file, which need the accepted draft and the paid expenses (a generic move to SCHEDULED,
     * SIGNED or REGISTERED would skip the draft, the acceptance, the payment or the presentation to the Registry).
     */
    private static final Map<TransferStatus, Set<TransferStatus>> NOTARY_MOVES = Map.of(
            NOTARY_ASSIGNED, EnumSet.of(DOCUMENTS_PENDING));

    public boolean notaryCanMoveTo(TransferStatus target) {
        return NOTARY_MOVES.getOrDefault(this, Set.of()).contains(target);
    }

    public Set<TransferStatus> notaryMoves() {
        Set<TransferStatus> moves = NOTARY_MOVES.get(this);
        return moves == null ? Set.of() : EnumSet.copyOf(moves);
    }

    public boolean isCancellable() {
        return BEFORE_SIGNATURE.contains(this);
    }

    public boolean isAssignable() {
        return BEFORE_SIGNATURE.contains(this);
    }
}
