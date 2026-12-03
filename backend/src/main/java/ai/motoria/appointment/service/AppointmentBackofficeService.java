package ai.motoria.appointment.service;

import ai.motoria.appointment.domain.Appointment;
import ai.motoria.appointment.domain.AppointmentActor;
import ai.motoria.appointment.domain.AppointmentStatus;
import ai.motoria.appointment.domain.SafePoint;
import ai.motoria.appointment.domain.SlotCalculator;
import ai.motoria.appointment.domain.TimeSlot;
import ai.motoria.appointment.dto.AppointmentResponse;
import ai.motoria.appointment.dto.AvailableSlotsResponse;
import ai.motoria.appointment.dto.SlotResponse;
import ai.motoria.appointment.event.AppointmentEventProducer;
import ai.motoria.appointment.exception.AppointmentErrorCodes;
import ai.motoria.appointment.repository.AppointmentRepository;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.security.CurrentUser;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Backoffice tray of appointments (add-citas-y-compraventa, design D3 and D4): the operator (BACKOFFICE or ADMIN)
 * confirms, proposes another slot, cancels with a reason and marks the visit completed or no-show.
 */
@ApplicationScoped
public class AppointmentBackofficeService {

    @Inject
    AppointmentRepository appointmentRepository;

    @Inject
    SafePointService safePointService;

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

    /**
     * @param status null lists the active ones (requested, proposed and confirmed), the next first
     */
    @Transactional
    public PageResponse<AppointmentResponse> list(AppointmentStatus status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Set<AppointmentStatus> statuses = status == null ? AppointmentStatus.ACTIVE : EnumSet.of(status);
        PanacheQuery<Appointment> query = appointmentRepository.pageByStatuses(statuses, safePage, safeSize);
        return new PageResponse<>(views.forBackoffice(query.list()), safePage, safeSize, query.count());
    }

    /** Free slots to propose instead of the current one (its own slot does not count as taken). */
    @Transactional
    public AvailableSlotsResponse alternatives(UUID appointmentId) {
        Appointment appointment = find(appointmentId);
        SafePoint point = safePointService.find(appointment.getSafePointId());
        List<SlotResponse> slots = slotFinder.freeSlots(appointment.getListingId(), appointment.getVehicleId(), point,
                        Instant.now(), appointment.getId())
                .stream()
                .map(AvailabilityService::toResponse)
                .toList();
        return new AvailableSlotsResponse(appointment.getListingId(), point.getId(), settings.zone().getId(),
                settings.slotMinutes(), slots);
    }

    @Audited
    @Transactional
    public AppointmentResponse confirm(UUID appointmentId) {
        Appointment appointment = find(appointmentId);
        appointment.confirm(actor(), Instant.now());
        events.confirmed(appointment);
        return views.forBackoffice(appointment);
    }

    /**
     * The proposed slot must be offered by the availability and the safe point and free of other appointments of the
     * vehicle; the minimum notice does not apply to Motoria, but the slot must be in the future.
     */
    @Audited
    @Transactional
    public AppointmentResponse proposeReschedule(UUID appointmentId, Instant startsAt) {
        Appointment appointment = find(appointmentId);
        Instant now = Instant.now();
        SafePoint point = safePointService.find(appointment.getSafePointId());
        TimeSlot slot = SlotCalculator.slotAt(startsAt, settings.slotLength());
        SlotCalculator.Rules rules = slotFinder.rules(appointment.getListingId(), point);
        if (!SlotCalculator.isOffered(rules, slot.startsAt(), now)) {
            throw new BusinessRuleException(AppointmentErrorCodes.APPOINTMENT_SLOT_UNAVAILABLE,
                    "The slot is outside the availability of the seller or the safe point");
        }
        // Computed before flushing (design D6): after a lost race the transaction cannot query any more.
        List<TimeSlot> alternatives = AppointmentService.without(slotFinder.freeSlots(appointment.getListingId(),
                appointment.getVehicleId(), point, now, appointment.getId()), slot);
        List<TimeSlot> occupied = slotFinder.occupied(appointment.getVehicleId(), slot.startsAt(), slot.endsAt(),
                appointment.getId());
        if (!SlotCalculator.isFree(slot, occupied)) {
            throw AppointmentService.slotTaken(alternatives);
        }
        appointment.proposeReschedule(slot, actor(), now);
        try {
            appointmentRepository.flush();
        } catch (PersistenceException exception) {
            throw AppointmentService.raceLost(exception, alternatives);
        }
        events.rescheduleProposed(appointment);
        return views.forBackoffice(appointment);
    }

    @Audited
    @Transactional
    public AppointmentResponse cancel(UUID appointmentId, String reason) {
        Appointment appointment = find(appointmentId);
        appointment.cancel(AppointmentActor.MOTORIA, reason, actor(), Instant.now());
        events.cancelled(appointment);
        return views.forBackoffice(appointment);
    }

    @Audited
    @Transactional
    public AppointmentResponse complete(UUID appointmentId) {
        Appointment appointment = find(appointmentId);
        appointment.complete(actor(), Instant.now());
        return views.forBackoffice(appointment);
    }

    @Audited
    @Transactional
    public AppointmentResponse markNoShow(UUID appointmentId) {
        Appointment appointment = find(appointmentId);
        appointment.markNoShow(actor(), Instant.now());
        return views.forBackoffice(appointment);
    }

    private Appointment find(UUID appointmentId) {
        return appointmentRepository.findByIdOptional(appointmentId)
                .orElseThrow(() -> new NotFoundException(AppointmentErrorCodes.APPOINTMENT_NOT_FOUND,
                        "Appointment not found"));
    }

    private String actor() {
        return currentUser.id().toString();
    }
}
