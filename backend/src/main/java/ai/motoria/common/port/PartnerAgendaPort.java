package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code partner} (add-servicios-carro): the agenda of an allied partner seen by the car services module.
 * A service booking takes one slot of the partner's schedule, like an inspection session; both count against the same
 * bays and daily capacity. The services module never reads the partner schema.
 */
public interface PartnerAgendaPort {

    Optional<PartnerCard> find(UUID partnerId);

    List<PartnerCard> findAll(Collection<UUID> partnerIds);

    /** Free slots (at least one bay left) of an ACTIVE partner on a date within the booking window; empty otherwise. */
    List<AgendaSlot> freeSlots(UUID partnerId, LocalDate date);

    /** The first free slot from today within the booking window. */
    Optional<AgendaSlot> nextFree(UUID partnerId);

    /**
     * Locks the partner (joins the caller's transaction) and checks that the slot that starts at {@code startsAt} is
     * offered and has a bay left, so the caller can persist its booking without exceeding the capacity.
     *
     * @throws ai.motoria.common.exception.BusinessRuleException PARTNER_NOT_ACTIVE, PARTNER_SLOT_UNAVAILABLE or
     *                                                           PARTNER_SLOT_FULL
     */
    AgendaSlot reserve(UUID partnerId, Instant startsAt);

    /** Partners of which the user is an active operator. */
    List<UUID> partnersOfOperator(UUID userId);

    /** Active operators of a partner (to notify them). */
    List<UUID> operatorsOf(UUID partnerId);

    /**
     * @param kind name of {@code PartnerKind}
     */
    record PartnerCard(UUID id, String name, String kind, String province, String address, BigDecimal latitude,
                       BigDecimal longitude, boolean active) {
    }

    record AgendaSlot(Instant startsAt, Instant endsAt, int remaining) {
    }
}
