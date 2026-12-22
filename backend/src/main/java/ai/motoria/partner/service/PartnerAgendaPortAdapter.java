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
    public List<AgendaSlot> freeSlots(UUID partnerId, LocalDate date) {
        Partner partner = partnerRepository.findByIdOptional(partnerId).filter(Partner::isActive).orElse(null);
        ZoneId zone = settings.zone();
        LocalDate today = LocalDate.now(zone);
        if (partner == null || date == null || date.isBefore(today)
                || date.isAfter(today.plusDays(settings.maxDaysAhead()))) {
            return List.of();
        }
        return directory.slots(partner, date, zone).stream().filter(slot -> slot.remaining() > 0)
                .map(PartnerAgendaPortAdapter::slot).toList();
    }

    @Override
    @Transactional
    public Optional<AgendaSlot> nextFree(UUID partnerId) {
        Partner partner = partnerRepository.findByIdOptional(partnerId).filter(Partner::isActive).orElse(null);
        if (partner == null) {
            return Optional.empty();
        }
        ZoneId zone = settings.zone();
        LocalDate day = LocalDate.now(zone);
        for (int offset = 0; offset <= settings.maxDaysAhead(); offset++) {
            Optional<AvailabilityCalculator.Slot> free = directory.slots(partner, day.plusDays(offset), zone).stream()
                    .filter(slot -> slot.remaining() > 0).findFirst();
            if (free.isPresent()) {
                return free.map(PartnerAgendaPortAdapter::slot);
            }
        }
        return Optional.empty();
    }

    @Override
    @Transactional
    public AgendaSlot reserve(UUID partnerId, Instant startsAt) {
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

    private PartnerCard card(Partner partner) {
        return new PartnerCard(partner.getId(), partner.getLegalName(), partner.getKind().name(), partner.getProvince(),
                partner.getAddress(), partner.getLatitude(), partner.getLongitude(), partner.isActive());
    }

    private static AgendaSlot slot(AvailabilityCalculator.Slot slot) {
        return new AgendaSlot(slot.startsAt(), slot.endsAt(), slot.remaining());
    }
}
