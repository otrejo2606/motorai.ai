package ai.motoria.appointment.service;

import ai.motoria.appointment.domain.Appointment;
import ai.motoria.appointment.domain.AppointmentActor;
import ai.motoria.appointment.domain.AppointmentStatus;
import ai.motoria.appointment.domain.SafePoint;
import ai.motoria.appointment.domain.SlotCalculator;
import ai.motoria.appointment.domain.TimeSlot;
import ai.motoria.appointment.dto.AppointmentResponse;
import ai.motoria.appointment.dto.CreateAppointmentRequest;
import ai.motoria.appointment.event.AppointmentEventProducer;
import ai.motoria.appointment.exception.AppointmentErrorCodes;
import ai.motoria.appointment.repository.AppointmentRepository;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.ListingContactGates;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.security.CurrentUser;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Appointments of the buyer and the seller (add-citas-y-compraventa, design D3, D5 and D6): the buyer asks for a free
 * slot, either party cancels, the buyer accepts the slot Motoria proposed. "Mis citas" lists them as buyer or seller.
 */
@ApplicationScoped
public class AppointmentService {

    /** How many other free slots travel in the details of APPOINTMENT_SLOT_TAKEN. */
    static final int ALTERNATIVES = 5;

    /** Unique index of V14: one active appointment per buyer and listing. */
    static final String BUYER_ACTIVE_INDEX = "ux_appointment_listing_buyer_active";

    @Inject
    AppointmentRepository appointmentRepository;

    @Inject
    SafePointService safePointService;

    @Inject
    AvailabilityService availabilityService;

    @Inject
    SlotFinder slotFinder;

    @Inject
    AppointmentViews views;

    @Inject
    AppointmentEventProducer events;

    @Inject
    AppointmentSettings settings;

    @Inject
    CurrentUser currentUser;

    /** add-gama-alta-coleccion: «Solo compradores verificados». */
    @Inject
    ListingContactGates contactGates;

    /**
     * Double booking (design D6): the slot must be offered by the availability and the safe point and free; a taken
     * slot answers APPOINTMENT_SLOT_TAKEN with other free slots in details. The unique indexes of V14 settle a race:
     * the loser gets the same code and the same alternatives, or APPOINTMENT_ALREADY_ACTIVE when the race was the same
     * buyer twice.
     */
    @Audited
    @Transactional
    public AppointmentResponse request(CreateAppointmentRequest request) {
        UUID buyerId = currentUser.id();
        Instant now = Instant.now();
        ListingSaleSnapshot sale = availabilityService.publishedListing(request.listingId());
        if (buyerId.equals(sale.sellerId())) {
            throw new BusinessRuleException(AppointmentErrorCodes.APPOINTMENT_OWN_LISTING,
                    "The seller cannot book a visit to their own vehicle");
        }
        if (contactGates != null) {
            contactGates.requireBuyerAllowed(sale.listingId(), buyerId);
        }
        if (appointmentRepository.buyerHasActive(sale.listingId(), buyerId)) {
            throw new InvalidStateException(AppointmentErrorCodes.APPOINTMENT_ALREADY_ACTIVE,
                    "There is already an active appointment for this listing");
        }
        SafePoint point = availabilityService.activePoint(request.safePointId(), sale);
        TimeSlot slot = SlotCalculator.slotAt(request.startsAt(), settings.slotLength());
        SlotCalculator.Rules rules = slotFinder.rules(sale.listingId(), point);
        if (!SlotCalculator.isOffered(rules, slot.startsAt(), settings.earliestStart(now))) {
            throw new BusinessRuleException(AppointmentErrorCodes.APPOINTMENT_SLOT_UNAVAILABLE,
                    "The slot is outside the availability of the seller or the safe point");
        }
        // Computed before saving: after a lost race the transaction is aborted and cannot query any more.
        List<TimeSlot> alternatives = without(
                slotFinder.freeSlots(sale.listingId(), sale.vehicleId(), point, now, null), slot);
        List<TimeSlot> occupied = slotFinder.occupied(sale.vehicleId(), slot.startsAt(), slot.endsAt(), null);
        if (!SlotCalculator.isFree(slot, occupied)) {
            throw slotTaken(alternatives);
        }
        Appointment appointment = Appointment.request(sale.listingId(), sale.vehicleId(), sale.sellerId(), buyerId,
                point.getId(), slot, buyerId.toString(), now);
        try {
            appointmentRepository.persistAndFlush(appointment);
        } catch (PersistenceException exception) {
            throw raceLost(exception, alternatives);
        }
        events.requested(appointment);
        return views.forParty(appointment, buyerId);
    }

    /**
     * @param as BUYER (default) or SELLER
     */
    @Transactional
    public PageResponse<AppointmentResponse> mine(String as, int page, int size) {
        UUID userId = currentUser.id();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        PanacheQuery<Appointment> query = AppointmentViews.SELLER.equals(as)
                ? appointmentRepository.pageBySeller(userId, safePage, safeSize)
                : appointmentRepository.pageByBuyer(userId, safePage, safeSize);
        return new PageResponse<>(views.forParty(query.list(), userId), safePage, safeSize, query.count());
    }

    @Transactional
    public AppointmentResponse get(UUID appointmentId) {
        UUID userId = currentUser.id();
        return views.forParty(findForParty(appointmentId, userId), userId);
    }

    /** The buyer cancels as BUYER; the seller of the listing as SELLER. */
    @Audited
    @Transactional
    public AppointmentResponse cancel(UUID appointmentId, String reason) {
        UUID userId = currentUser.id();
        Appointment appointment = findForParty(appointmentId, userId);
        AppointmentActor actor = userId.equals(appointment.getBuyerId()) ? AppointmentActor.BUYER : AppointmentActor.SELLER;
        appointment.cancel(actor, reason, userId.toString(), Instant.now());
        events.cancelled(appointment);
        return views.forParty(appointment, userId);
    }

    /** Only the buyer accepts the slot Motoria proposed; the visit is then confirmed. */
    @Audited
    @Transactional
    public AppointmentResponse acceptReschedule(UUID appointmentId) {
        UUID userId = currentUser.id();
        Appointment appointment = findForParty(appointmentId, userId);
        if (!userId.equals(appointment.getBuyerId())) {
            throw new NotFoundException(AppointmentErrorCodes.APPOINTMENT_NOT_FOUND, "Appointment not found");
        }
        Instant now = Instant.now();
        TimeSlot proposed = appointment.getStatus() == AppointmentStatus.RESCHEDULE_PROPOSED
                ? new TimeSlot(appointment.getProposedStartsAt(), appointment.getProposedEndsAt())
                : null;
        // Computed before flushing (same reason as in request): other free slots if the proposed one was taken.
        List<TimeSlot> alternatives = proposed == null ? List.of() : without(slotFinder.freeSlots(
                appointment.getListingId(), appointment.getVehicleId(),
                safePointService.find(appointment.getSafePointId()), now, appointment.getId()), proposed);
        appointment.acceptReschedule(userId.toString(), now);
        try {
            appointmentRepository.flush();
        } catch (PersistenceException exception) {
            throw raceLost(exception, alternatives);
        }
        events.confirmed(appointment);
        return views.forParty(appointment, userId);
    }

    /** Someone who is not a party gets the same 404 as a missing appointment: nothing leaks. */
    Appointment findForParty(UUID appointmentId, UUID userId) {
        return appointmentRepository.findByIdOptional(appointmentId)
                .filter(appointment -> appointment.isParty(userId))
                .orElseThrow(() -> new NotFoundException(AppointmentErrorCodes.APPOINTMENT_NOT_FOUND,
                        "Appointment not found"));
    }

    /**
     * Translates a unique violation lost to a concurrent request (design D6) without querying: the index of one active
     * appointment per buyer and listing answers APPOINTMENT_ALREADY_ACTIVE; the slot indexes answer
     * APPOINTMENT_SLOT_TAKEN with the alternatives computed before saving. Any other error is rethrown.
     */
    static RuntimeException raceLost(PersistenceException exception, List<TimeSlot> alternatives) {
        if (!UniqueViolations.isUniqueViolation(exception)) {
            return exception;
        }
        if (UniqueViolations.isViolationOf(exception, BUYER_ACTIVE_INDEX)) {
            return new InvalidStateException(AppointmentErrorCodes.APPOINTMENT_ALREADY_ACTIVE,
                    "There is already an active appointment for this listing");
        }
        return slotTaken(alternatives);
    }

    /** The free slots except the one that was just asked for. */
    static List<TimeSlot> without(List<TimeSlot> free, TimeSlot taken) {
        return free.stream()
                .filter(slot -> !slot.startsAt().equals(taken.startsAt()))
                .toList();
    }

    /** APPOINTMENT_SLOT_TAKEN (HTTP 409) with up to five other free slots (ISO instants) in details. */
    static MotoriaException slotTaken(List<TimeSlot> free) {
        return new MotoriaException(409, AppointmentErrorCodes.APPOINTMENT_SLOT_TAKEN, "The slot was taken",
                free.stream()
                        .limit(ALTERNATIVES)
                        .map(slot -> slot.startsAt().toString())
                        .toList());
    }
}
