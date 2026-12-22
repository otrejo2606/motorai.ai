package ai.motoria.partner.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.PartnerAgendaPort;
import ai.motoria.partner.domain.AvailabilityCalculator;
import ai.motoria.partner.domain.Partner;
import ai.motoria.partner.domain.PartnerOperator;
import ai.motoria.partner.exception.PartnerErrorCodes;
import ai.motoria.partner.repository.PartnerOperatorRepository;
import ai.motoria.partner.repository.PartnerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of {@link PartnerAgendaPort} (add-servicios-carro). The slots are the same ones the inspection
 * sessions use ({@link PartnerDirectoryService#slots}), which already count the service bookings, so a partner never
 * takes more cars than its bays and daily capacity whatever the source of the booking.
 */
@ApplicationScoped
public class PartnerAgendaPortAdapter implements PartnerAgendaPort {

    @Inject
    PartnerRepository partnerRepository;

    @Inject
    PartnerOperatorRepository operatorRepository;

    @Inject
    PartnerDirectoryService directory;

    @Inject
    PartnerSettings settings;

    @Override
    @Transactional
    public Optional<PartnerCard> find(UUID partnerId) {
        return partnerId == null ? Optional.empty() : partnerRepository.findByIdOptional(partnerId).map(this::card);
    }

    @Override
    @Transactional
    public List<PartnerCard> findAll(Collection<UUID> partnerIds) {
        if (partnerIds == null || partnerIds.isEmpty()) {
            return List.of();
        }
        return partnerRepository.list("id in ?1", List.copyOf(partnerIds)).stream().map(this::card).toList();
    }

    @Override
    @Transactional
    public List<AgendaSlot> freeSlots(UUID partnerId, LocalDate date, Duration duration) {
        Partner partner = partnerRepository.findByIdOptional(partnerId).filter(Partner::isActive).orElse(null);
        ZoneId zone = settings.zone();
        LocalDate today = LocalDate.now(zone);
        if (partner == null || date == null || date.isBefore(today)
                || date.isAfter(today.plusDays(settings.maxDaysAhead()))) {
            return List.of();
        }
        return free(partner, date, zone, positive(duration));
    }

    @Override
    @Transactional
    public Optional<AgendaSlot> nextFree(UUID partnerId, Duration duration) {
        Partner partner = partnerRepository.findByIdOptional(partnerId).filter(Partner::isActive).orElse(null);
        if (partner == null) {
            return Optional.empty();
        }
        ZoneId zone = settings.zone();
        LocalDate day = LocalDate.now(zone);
        Duration length = positive(duration);
        for (int offset = 0; offset <= settings.maxDaysAhead(); offset++) {
            List<AgendaSlot> free = free(partner, day.plusDays(offset), zone, length);
            if (!free.isEmpty()) {
                return Optional.of(free.get(0));
            }
        }
        return Optional.empty();
    }

    /** Slots of a day where a service of {@code length} can start: the one calculation of the availability. */
    private List<AgendaSlot> free(Partner partner, LocalDate date, ZoneId zone, Duration length) {
        AvailabilityCalculator.Schedule schedule = PartnerDirectoryService.schedule(partner);
        Instant dayStart = date.atStartOfDay(zone).toInstant();
        List<AvailabilityCalculator.Busy> busy = directory.busy(partner, dayStart,
                date.plusDays(1).atStartOfDay(zone).toInstant().plus(length));
        return directory.slots(partner, date, zone).stream().filter(slot -> slot.remaining() > 0)
                .filter(slot -> AvailabilityCalculator.endsByClosing(schedule, zone, slot.startsAt(), length)
                        && AvailabilityCalculator.bayFree(schedule, busy, slot.startsAt(), length))
                .map(PartnerAgendaPortAdapter::slot).toList();
    }

    @Override
    @Transactional
    public AgendaSlot reserve(UUID partnerId, Instant startsAt, Duration duration) {
        Partner partner = partnerRepository.findForBooking(partnerId)
                .orElseThrow(() -> new NotFoundException(PartnerErrorCodes.PARTNER_NOT_FOUND, "Partner not found"));
        if (!partner.isActive()) {
            throw new BusinessRuleException(PartnerErrorCodes.PARTNER_NOT_ACTIVE, "The partner does not receive bookings");
        }
        if (startsAt == null) {
            throw new BusinessRuleException(PartnerErrorCodes.PARTNER_SLOT_UNAVAILABLE, "A slot is required");
        }
        ZoneId zone = settings.zone();
        LocalDate date = startsAt.atZone(zone).toLocalDate();
        LocalDate today = LocalDate.now(zone);
        if (date.isBefore(today) || date.isAfter(today.plusDays(settings.maxDaysAhead()))) {
            throw new InvalidRequestException(PartnerErrorCodes.PARTNER_DATE_OUT_OF_RANGE, "The date is out of range");
        }
        AvailabilityCalculator.Slot slot = AvailabilityCalculator.find(directory.slots(partner, date, zone), startsAt)
                .orElseThrow(() -> new BusinessRuleException(PartnerErrorCodes.PARTNER_SLOT_UNAVAILABLE,
                        "The partner has no slot at that time"));
        if (slot.remaining() <= 0) {
            throw new BusinessRuleException(PartnerErrorCodes.PARTNER_SLOT_FULL, "The slot is full");
        }
        // The service holds a bay from its start to its end, not only the slot where it starts.
        Duration length = positive(duration);
        AvailabilityCalculator.Schedule schedule = PartnerDirectoryService.schedule(partner);
        if (!AvailabilityCalculator.endsByClosing(schedule, zone, slot.startsAt(), length)) {
            throw new BusinessRuleException(PartnerErrorCodes.PARTNER_SLOT_UNAVAILABLE,
                    "The service would end after the partner closes");
        }
        if (!AvailabilityCalculator.bayFree(schedule,
                directory.busy(partner, slot.startsAt(), slot.startsAt().plus(length)), slot.startsAt(), length)) {
            throw new BusinessRuleException(PartnerErrorCodes.PARTNER_SLOT_FULL,
                    "No bay is free for the whole service");
        }
        return slot(slot);
    }

    @Override
    @Transactional
    public List<UUID> partnersOfOperator(UUID userId) {
        if (userId == null) {
            return List.of();
        }
        return operatorRepository.listActiveByUser(userId).stream().map(PartnerOperator::getPartnerId).distinct()
                .toList();
    }

    @Override
    @Transactional
    public List<UUID> operatorsOf(UUID partnerId) {
        return operatorRepository.listByPartner(partnerId).stream().filter(PartnerOperator::isActive)
                .map(PartnerOperator::getUserId).toList();
    }

    private static Duration positive(Duration duration) {
        return duration == null || duration.isNegative() || duration.isZero() ? Duration.ofMinutes(1) : duration;
    }

    private PartnerCard card(Partner partner) {
        return new PartnerCard(partner.getId(), partner.getLegalName(), partner.getKind().name(), partner.getProvince(),
                partner.getAddress(), partner.getLatitude(), partner.getLongitude(), partner.isActive());
    }

    private static AgendaSlot slot(AvailabilityCalculator.Slot slot) {
        return new AgendaSlot(slot.startsAt(), slot.endsAt(), slot.remaining());
    }
}
