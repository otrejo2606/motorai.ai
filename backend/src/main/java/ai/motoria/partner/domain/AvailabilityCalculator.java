package ai.motoria.partner.domain;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Free slots of a partner on a date (F2 design D7): slots of {@code slotMinutes} between opening and closing on
 * working days, in the partner's zone; each slot holds {@code bays} sessions and the day holds at most
 * {@code dailyCapacity}. Slots that start before {@code now + minLead} are not offered.
 */
public final class AvailabilityCalculator {

    private AvailabilityCalculator() {
    }

    public record Schedule(
            LocalTime openingTime,
            LocalTime closingTime,
            int slotMinutes,
            int bays,
            int dailyCapacity,
            List<DayOfWeek> workingDays) {
    }

    public record Slot(
            Instant startsAt,
            Instant endsAt,
            int remaining) {
    }

    /**
     * @param booked start time of every active appointment of the partner on that date
     */
    public static List<Slot> slots(Schedule schedule, LocalDate date, ZoneId zone, List<Instant> booked, Instant now,
                                   Duration minLead) {
        if (!schedule.workingDays().contains(date.getDayOfWeek()) || schedule.slotMinutes() <= 0) {
            return List.of();
        }
        Map<Instant, Long> perSlot = booked.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        boolean dayFull = booked.size() >= schedule.dailyCapacity();
        Instant earliest = now.plus(minLead);
        List<Slot> slots = new ArrayList<>();
        LocalTime start = schedule.openingTime();
        while (!start.plusMinutes(schedule.slotMinutes()).isAfter(schedule.closingTime())
                && start.plusMinutes(schedule.slotMinutes()).isAfter(start)) {
            Instant startsAt = date.atTime(start).atZone(zone).toInstant();
            Instant endsAt = startsAt.plus(Duration.ofMinutes(schedule.slotMinutes()));
            if (!startsAt.isBefore(earliest)) {
                int used = perSlot.getOrDefault(startsAt, 0L).intValue();
                int remaining = dayFull ? 0 : Math.max(0, schedule.bays() - used);
                slots.add(new Slot(startsAt, endsAt, remaining));
            }
            start = start.plusMinutes(schedule.slotMinutes());
        }
        return slots;
    }

    /**
     * The offered slot that starts exactly at {@code startsAt}, if any.
     */
    public static Optional<Slot> find(List<Slot> slots, Instant startsAt) {
        return slots.stream().filter(slot -> slot.startsAt().equals(startsAt)).findFirst();
    }
}
