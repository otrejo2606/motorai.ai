package ai.motoria.appointment.service;

import ai.motoria.appointment.domain.AvailabilityRules;
import ai.motoria.appointment.domain.AvailabilityWindow;
import ai.motoria.appointment.domain.BlockedDate;
import ai.motoria.appointment.domain.SafePoint;
import ai.motoria.appointment.domain.TimeSlot;
import ai.motoria.appointment.domain.WeeklyWindow;
import ai.motoria.appointment.dto.AvailabilityRequest;
import ai.motoria.appointment.dto.AvailabilityResponse;
import ai.motoria.appointment.dto.AvailableSlotsResponse;
import ai.motoria.appointment.dto.SlotResponse;
import ai.motoria.appointment.exception.AppointmentErrorCodes;
import ai.motoria.appointment.repository.AvailabilityWindowRepository;
import ai.motoria.appointment.repository.BlockedDateRepository;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.Roles;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Weekly availability of the seller per listing, blocked dates and the free slots a buyer can book
 * (add-citas-y-compraventa, design D5). The seller declares it in the sell wizard and can change it while the listing is
 * active; it never changes appointments already requested.
 */
@ApplicationScoped
public class AvailabilityService {

    @Inject
    AvailabilityWindowRepository windowRepository;

    @Inject
    BlockedDateRepository blockedDateRepository;

    @Inject
    SafePointService safePointService;

    @Inject
    SlotFinder slotFinder;

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    CurrentUser currentUser;

    @Inject
    AppointmentSettings settings;

    @Transactional
    public AvailabilityResponse get(UUID listingId) {
        assertSeller(listingId);
        return view(listingId);
    }

    @Audited
    @Transactional
    public AvailabilityResponse replace(UUID listingId, AvailabilityRequest request) {
        ListingSaleSnapshot sale = assertSeller(listingId);
        List<WeeklyWindow> windows = WindowParser.parse(request.windows(),
                AppointmentErrorCodes.APPOINTMENT_AVAILABILITY_INVALID);
        TreeSet<LocalDate> blocked = new TreeSet<>(request.blockedDates());
        List<String> problems = AvailabilityRules.blockedDateProblems(blocked, settings.today(Instant.now()));
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(AppointmentErrorCodes.APPOINTMENT_AVAILABILITY_INVALID,
                    "The blocked dates are not valid", problems);
        }
        windowRepository.deleteByListing(listingId);
        blockedDateRepository.deleteByListing(listingId);
        windowRepository.getEntityManager().flush();
        for (WeeklyWindow window : windows) {
            windowRepository.persist(AvailabilityWindow.of(listingId, sale.sellerId(), window));
        }
        for (LocalDate date : blocked) {
            blockedDateRepository.persist(BlockedDate.of(listingId, sale.sellerId(), date));
        }
        return view(listingId);
    }

    /**
     * Free slots of a published listing at an active safe point. Anyone may ask, even without a session
     * (add-disponibilidad-publica-precio-tarjeta): it does not read the current user and the seller's own data never
     * travels.
     */
    @Transactional
    public AvailableSlotsResponse slots(UUID listingId, UUID safePointId) {
        ListingSaleSnapshot sale = publishedListing(listingId);
        SafePoint point = activePoint(safePointId, sale);
        List<SlotResponse> slots = slotFinder.freeSlots(listingId, sale.vehicleId(), point, Instant.now(), null)
                .stream()
                .map(AvailabilityService::toResponse)
                .toList();
        return new AvailableSlotsResponse(listingId, safePointId, settings.zone().getId(), settings.slotMinutes(),
                slots);
    }

    ListingSaleSnapshot publishedListing(UUID listingId) {
        ListingSaleSnapshot sale = listingSalePort.findSale(listingId)
                .orElseThrow(() -> new BusinessRuleException(AppointmentErrorCodes.APPOINTMENT_LISTING_NOT_AVAILABLE,
                        "The listing is not available for visits"));
        if (!sale.isPublished()) {
            throw new BusinessRuleException(AppointmentErrorCodes.APPOINTMENT_LISTING_NOT_AVAILABLE,
                    "The listing is not available for visits");
        }
        return sale;
    }

    SafePoint activePoint(UUID safePointId, ListingSaleSnapshot sale) {
        SafePoint point = safePointService.find(safePointId);
        if (!point.isActive() || !point.getCountryCode().equals(sale.countryCode())) {
            throw new BusinessRuleException(AppointmentErrorCodes.APPOINTMENT_SAFE_POINT_INACTIVE,
                    "The safe point does not take appointments");
        }
        return point;
    }

    private ListingSaleSnapshot assertSeller(UUID listingId) {
        ListingSaleSnapshot sale = listingSalePort.findSale(listingId)
                .orElseThrow(() -> new BusinessRuleException(AppointmentErrorCodes.APPOINTMENT_LISTING_NOT_AVAILABLE,
                        "The listing does not exist"));
        boolean owner = currentUser.id().equals(sale.sellerId());
        if (!owner && !currentUser.hasRole(Roles.ADMIN)) {
            throw new ForbiddenOperationException(AppointmentErrorCodes.APPOINTMENT_ACCESS_DENIED,
                    "Only the seller manages the availability of the listing");
        }
        return sale;
    }

    private AvailabilityResponse view(UUID listingId) {
        List<WeeklyWindow> windows = windowRepository.listByListing(listingId).stream()
                .map(AvailabilityWindow::toWindow)
                .toList();
        List<LocalDate> blocked = blockedDateRepository.listByListing(listingId).stream()
                .map(BlockedDate::getBlockedOn)
                .toList();
        return new AvailabilityResponse(listingId, AppointmentViews.toDtos(windows), blocked, settings.zone().getId(),
                settings.slotMinutes());
    }

    static SlotResponse toResponse(TimeSlot slot) {
        return new SlotResponse(slot.startsAt(), slot.endsAt());
    }
}
