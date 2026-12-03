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
 */
public enum TransferStatus {
    REQUESTED,
    NOTARY_ASSIGNED,
    DOCUMENTS_PENDING,
    SCHEDULED,
    SIGNED,
    REGISTERED,
    CANCELLED;

    /** States in which the backoffice may assign or reassign a notary and anyone may cancel. */
    public static final Set<TransferStatus> BEFORE_SIGNATURE =
            EnumSet.of(REQUESTED, NOTARY_ASSIGNED, DOCUMENTS_PENDING, SCHEDULED);

    /** States the backoffice tray shows by default: still to be worked. */
    public static final Set<TransferStatus> OPEN =
            EnumSet.of(REQUESTED, NOTARY_ASSIGNED, DOCUMENTS_PENDING, SCHEDULED, SIGNED);

    /** Moves the assigned notary may make. */
    private static final Map<TransferStatus, Set<TransferStatus>> NOTARY_MOVES = Map.of(
            NOTARY_ASSIGNED, EnumSet.of(DOCUMENTS_PENDING, SCHEDULED),
            DOCUMENTS_PENDING, EnumSet.of(SCHEDULED),
            SCHEDULED, EnumSet.of(DOCUMENTS_PENDING, SIGNED),
            SIGNED, EnumSet.of(REGISTERED));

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
