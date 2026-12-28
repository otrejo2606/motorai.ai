package ai.motoria.partner.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ServiceBookingLoadPort;
import ai.motoria.partner.domain.AvailabilityCalculator;
import ai.motoria.partner.domain.Partner;
import ai.motoria.partner.domain.PartnerOffering;
import ai.motoria.partner.dto.AvailabilityResponse;
import ai.motoria.partner.dto.PartnerSummaryResponse;
import ai.motoria.partner.exception.PartnerErrorCodes;
import ai.motoria.partner.mapper.PartnerMapper;
import ai.motoria.partner.repository.AppointmentRepository;
import ai.motoria.partner.repository.PartnerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Public directory of ACTIVE partners and their free slots (red-aliados "Agenda de sesiones").
 */
@ApplicationScoped
public class PartnerDirectoryService {

    private static final int DIRECTORY_LIMIT = 500;

    @Inject
    PartnerRepository partnerRepository;

    @Inject
    AppointmentRepository appointmentRepository;

    @Inject
    PartnerMapper partnerMapper;

    @Inject
    PartnerSettings settings;

    /** add-servicios-carro: service bookings take slots of the same agenda (absent in unit tests). */
    @Inject
    Instance<ServiceBookingLoadPort> serviceBookings;

    /**
     * The service filter runs in memory over the active partners of the province (the pilot has 3 to 5 partners;
     * services are stored as JSON).
     */
    @Transactional
    public PageResponse<PartnerSummaryResponse> listActive(String province, PartnerOffering service, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        List<Partner> matching = partnerRepository.findActive(province, 0, DIRECTORY_LIMIT).list().stream()
                .filter(partner -> service == null || partner.offers(service))
                .toList();
        List<PartnerSummaryResponse> items = matching.stream()
                .skip((long) safePage * safeSize)
                .limit(safeSize)
                .map(partnerMapper::toSummary)
                .toList();
        return new PageResponse<>(items, safePage, safeSize, matching.size());
    }

    @Transactional
    public AvailabilityResponse availability(UUID partnerId, LocalDate date) {
        Partner partner = partnerRepository.findByIdOptional(partnerId)
                .filter(Partner::isActive)
                .orElseThrow(() -> new NotFoundException(PartnerErrorCodes.PARTNER_NOT_FOUND, "Partner not found"));
        ZoneId zone = settings.zone();
        LocalDate today = LocalDate.now(zone);
        if (date == null || date.isBefore(today) || date.isAfter(today.plusDays(settings.maxDaysAhead()))) {
            throw new InvalidRequestException(PartnerErrorCodes.PARTNER_DATE_OUT_OF_RANGE, "The date is out of range");
        }
        List<AvailabilityCalculator.Slot> slots = slots(partner, date, zone);
        return new AvailabilityResponse(partner.getId(), date, zone.getId(), slots.stream()
                .map(slot -> new AvailabilityResponse.Slot(slot.startsAt(), slot.endsAt(), slot.remaining()))
                .toList());
    }

    List<AvailabilityCalculator.Slot> slots(Partner partner, LocalDate date, ZoneId zone) {
        Instant dayStart = date.atStartOfDay(zone).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant();
        return AvailabilityCalculator.slotsFor(schedule(partner), date, zone, busy(partner, dayStart, dayEnd),
                Instant.now(), settings.minLead());
    }

    /**
     * What holds a bay of the partner at some moment of [from, to): its active inspection sessions and the car service
     * bookings, each from its start to its end.
     */
    List<AvailabilityCalculator.Busy> busy(Partner partner, Instant from, Instant to) {
        List<AvailabilityCalculator.Busy> busy = new ArrayList<>();
        appointmentRepository.activeOverlapping(partner.getId(), from, to).forEach(appointment -> busy.add(
                new AvailabilityCalculator.Busy(appointment.getStartsAt(), appointment.getEndsAt())));
        if (serviceBookings != null) {
            serviceBookings.forEach(load -> load.activeIntervals(partner.getId(), from, to).forEach(interval ->
                    busy.add(new AvailabilityCalculator.Busy(interval.startsAt(), interval.endsAt()))));
        }
        return busy;
    }

    static AvailabilityCalculator.Schedule schedule(Partner partner) {
        return new AvailabilityCalculator.Schedule(
                partner.getOpeningTime(),
                partner.getClosingTime(),
                partner.getSlotMinutes(),
                partner.getBays(),
                partner.getDailyCapacity(),
                partner.getWorkingDayList());
    }
}
