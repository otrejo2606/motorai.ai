package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Duration;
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

    /**
     * Slots of an ACTIVE partner on a date within the booking window where a service of {@code duration} can start: a
     * bay stays free from the start to the end of the service and, when the service fits in a working day, it ends by
     * the closing time. Empty otherwise.
     */
    List<AgendaSlot> freeSlots(UUID partnerId, LocalDate date, Duration duration);

    /**
     * The first slot from today within the booking window where a service of {@code duration} can start, with the same
     * rules as {@link #freeSlots}: a slot it returns is one the availability of that day offers.
     */
    Optional<AgendaSlot> nextFree(UUID partnerId, Duration duration);

    /**
     * Locks the partner (joins the caller's transaction) and checks that the slot that starts at {@code startsAt} is
     * offered and that a bay is free for the whole service ({@code startsAt} to {@code startsAt + duration}), so the
     * caller can persist its booking without exceeding the capacity. A service that fits in a working day must end by
     * the closing time of the partner.
     *
     * @throws ai.motoria.common.exception.BusinessRuleException PARTNER_NOT_ACTIVE, PARTNER_SLOT_UNAVAILABLE (no slot
     *                                                           at that time, or the service would end after closing)
     *                                                           or PARTNER_SLOT_FULL
     */
    AgendaSlot reserve(UUID partnerId, Instant startsAt, Duration duration);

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
