package ai.motoria.appointment.service;

import ai.motoria.appointment.domain.Appointment;
import ai.motoria.appointment.domain.AvailabilityWindow;
import ai.motoria.appointment.domain.BlockedDate;
import ai.motoria.appointment.domain.SafePoint;
import ai.motoria.appointment.domain.SlotCalculator;
import ai.motoria.appointment.domain.TimeSlot;
import ai.motoria.appointment.domain.WeeklyWindow;
import ai.motoria.appointment.repository.AppointmentRepository;
import ai.motoria.appointment.repository.AvailabilityWindowRepository;
import ai.motoria.appointment.repository.BlockedDateRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Reads what {@link SlotCalculator} needs for a listing at a safe point (add-citas-y-compraventa, design D5).
 */
@ApplicationScoped
public class SlotFinder {

    @Inject
    AvailabilityWindowRepository windowRepository;

    @Inject
    BlockedDateRepository blockedDateRepository;

    @Inject
    AppointmentRepository appointmentRepository;

    @Inject
    AppointmentSettings settings;

    public SlotCalculator.Rules rules(UUID listingId, SafePoint point) {
        List<WeeklyWindow> windows = windowRepository.listByListing(listingId).stream()
                .map(AvailabilityWindow::toWindow)
                .toList();
        Set<LocalDate> blocked = blockedDateRepository.listByListing(listingId).stream()
                .map(BlockedDate::getBlockedOn)
                .collect(Collectors.toSet());
        return new SlotCalculator.Rules(settings.zone(), settings.slotLength(), windows, blocked, point.hours());
    }

    /**
     * Slots held by the active appointments of the vehicle in the range, leaving out {@code excludedId} (the appointment
     * being rescheduled).
     */
    public List<TimeSlot> occupied(UUID vehicleId, Instant from, Instant to, UUID excludedId) {
        List<TimeSlot> slots = new ArrayList<>();
        for (Appointment appointment : appointmentRepository.listActiveForVehicle(vehicleId, from, to)) {
            if (appointment.getId().equals(excludedId)) {
                continue;
            }
            slots.add(appointment.slot());
            if (appointment.getProposedStartsAt() != null) {
                slots.add(new TimeSlot(appointment.getProposedStartsAt(), appointment.getProposedEndsAt()));
            }
        }
        return slots;
    }

    /** Free slots for the booking window (today plus the horizon), after the minimum notice. */
    public List<TimeSlot> freeSlots(UUID listingId, UUID vehicleId, SafePoint point, Instant now, UUID excludedId) {
        SlotCalculator.Rules rules = rules(listingId, point);
        LocalDate today = settings.today(now);
        int days = settings.horizonDays() + 1;
        Instant to = today.plusDays(days + 1L).atStartOfDay(settings.zone()).toInstant();
        List<TimeSlot> occupied = occupied(vehicleId, now, to, excludedId);
        return SlotCalculator.freeSlots(rules, today, days, settings.earliestStart(now), occupied);
    }
}
