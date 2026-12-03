package ai.motoria.appointment.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Life cycle of a visit to see the vehicle at a safe point (add-citas-y-compraventa, design D3). The codes are the same
 * as the CHECK appointment_status_ck of V14.
 * <ul>
 *     <li>REQUESTED: the buyer asked for a slot; Motoria has not confirmed it yet;</li>
 *     <li>CONFIRMED: Motoria confirmed it, or the buyer accepted the slot Motoria proposed;</li>
 *     <li>RESCHEDULE_PROPOSED: Motoria proposed another slot and waits for the buyer;</li>
 *     <li>CANCELLED_BY_BUYER, CANCELLED_BY_SELLER, CANCELLED_BY_MOTORIA: final, by who cancelled;</li>
 *     <li>COMPLETED and NO_SHOW: final, marked by Motoria once the visit started.</li>
 * </ul>
 */
public enum AppointmentStatus {
    REQUESTED,
    CONFIRMED,
    RESCHEDULE_PROPOSED,
    CANCELLED_BY_BUYER,
    CANCELLED_BY_SELLER,
    CANCELLED_BY_MOTORIA,
    COMPLETED,
    NO_SHOW;

    /** Statuses that hold the slot (partial unique indexes of V14). */
    public static final Set<AppointmentStatus> ACTIVE = EnumSet.of(REQUESTED, CONFIRMED, RESCHEDULE_PROPOSED);

    private static final Set<AppointmentStatus> CANCELLED =
            EnumSet.of(CANCELLED_BY_BUYER, CANCELLED_BY_SELLER, CANCELLED_BY_MOTORIA);

    private static final Map<AppointmentStatus, Set<AppointmentStatus>> TRANSITIONS = Map.of(
            REQUESTED, union(EnumSet.of(CONFIRMED, RESCHEDULE_PROPOSED), CANCELLED),
            RESCHEDULE_PROPOSED, union(EnumSet.of(CONFIRMED, RESCHEDULE_PROPOSED), CANCELLED),
            CONFIRMED, union(EnumSet.of(RESCHEDULE_PROPOSED, COMPLETED, NO_SHOW), CANCELLED));

    public boolean isActive() {
        return ACTIVE.contains(this);
    }

    public boolean isCancelled() {
        return CANCELLED.contains(this);
    }

    public boolean canMoveTo(AppointmentStatus target) {
        return TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }

    /**
     * Privacy (Ley 8968, design D8): the parties see each other's phone and e-mail only once Motoria confirmed the visit,
     * and keep seeing them after it took place. Never while it is requested, proposed, cancelled or missed.
     */
    public boolean sharesContact() {
        return this == CONFIRMED || this == COMPLETED;
    }

    private static Set<AppointmentStatus> union(Set<AppointmentStatus> first, Set<AppointmentStatus> second) {
        EnumSet<AppointmentStatus> all = EnumSet.noneOf(AppointmentStatus.class);
        all.addAll(first);
        all.addAll(second);
        return all;
    }
}
