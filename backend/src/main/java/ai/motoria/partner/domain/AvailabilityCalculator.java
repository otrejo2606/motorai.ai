package ai.motoria.partner.domain;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
     * Time a bay is taken: an inspection session takes its slot; a car service takes from its start to its end (start
     * plus the duration of the service), which may cover several slots and, for long jobs, several days.
     */
    public record Busy(
            Instant startsAt,
            Instant endsAt) {

        public boolean overlaps(Instant from, Instant to) {
            return startsAt.isBefore(to) && endsAt.isAfter(from);
        }
    }

    /**
     * @param booked start time of every active appointment of the partner on that date; each one takes one slot
     */
    public static List<Slot> slots(Schedule schedule, LocalDate date, ZoneId zone, List<Instant> booked, Instant now,
                                   Duration minLead) {
        Duration slot = Duration.ofMinutes(Math.max(1, schedule.slotMinutes()));
        return slotsFor(schedule, date, zone, booked.stream().map(start -> new Busy(start, start.plus(slot))).toList(),
                now, minLead);
    }

    /**
     * Slots of the date with the bays left in each one: a slot loses a bay for every busy interval that overlaps it,
     * not only for the ones that start in it. The day is full when the visits of the day reach the daily capacity.
     *
     * @param busy active appointments and service bookings of the partner (those outside the date are ignored)
     */
    public static List<Slot> slotsFor(Schedule schedule, LocalDate date, ZoneId zone, List<Busy> busy, Instant now,
                                      Duration minLead) {
        if (!schedule.workingDays().contains(date.getDayOfWeek()) || schedule.slotMinutes() <= 0) {
            return List.of();
        }
        Instant dayStart = date.atStartOfDay(zone).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant();
        List<Busy> ofDay = busy.stream().filter(interval -> interval.overlaps(dayStart, dayEnd)).toList();
        boolean dayFull = ofDay.size() >= schedule.dailyCapacity();
        Instant earliest = now.plus(minLead);
        List<Slot> slots = new ArrayList<>();
        LocalTime start = schedule.openingTime();
        while (!start.plusMinutes(schedule.slotMinutes()).isAfter(schedule.closingTime())
                && start.plusMinutes(schedule.slotMinutes()).isAfter(start)) {
            Instant startsAt = date.atTime(start).atZone(zone).toInstant();
            Instant endsAt = startsAt.plus(Duration.ofMinutes(schedule.slotMinutes()));
            if (!startsAt.isBefore(earliest)) {
                int used = (int) ofDay.stream().filter(interval -> interval.overlaps(startsAt, endsAt)).count();
                int remaining = dayFull ? 0 : Math.max(0, schedule.bays() - used);
                slots.add(new Slot(startsAt, endsAt, remaining));
            }
            start = start.plusMinutes(schedule.slotMinutes());
        }
        return slots;
    }

    /**
     * Whether a visit of {@code duration} that starts at {@code startsAt} ends by the closing time of its day. A job
     * longer than the working day (body and paint, a wrap: the car stays several days) can never end the same day, so
     * the rule does not apply to it.
     */
    public static boolean endsByClosing(Schedule schedule, ZoneId zone, Instant startsAt, Duration duration) {
        Duration workingDay = Duration.between(schedule.openingTime(), schedule.closingTime());
        if (duration.compareTo(workingDay) > 0) {
            return true;
        }
        LocalDate date = startsAt.atZone(zone).toLocalDate();
        Instant closing = date.atTime(schedule.closingTime()).atZone(zone).toInstant();
        return !startsAt.plus(duration).isAfter(closing);
    }

    /**
     * Whether a bay stays free during the whole interval {@code [startsAt, startsAt + duration)}: at no moment the
     * busy intervals that overlap it reach the number of bays.
     */
    public static boolean bayFree(Schedule schedule, List<Busy> busy, Instant startsAt, Duration duration) {
        Instant endsAt = startsAt.plus(duration);
        List<Busy> overlapping = busy.stream().filter(interval -> interval.overlaps(startsAt, endsAt)).toList();
        if (overlapping.size() < schedule.bays()) {
            return true;
        }
        // The highest number of simultaneous visits is reached at the start of the interval or of one of the visits.
        List<Instant> moments = new ArrayList<>();
        moments.add(startsAt);
        overlapping.stream().map(Busy::startsAt).filter(start -> start.isAfter(startsAt)).forEach(moments::add);
        for (Instant moment : moments) {
            long simultaneous = overlapping.stream()
                    .filter(interval -> !interval.startsAt().isAfter(moment) && interval.endsAt().isAfter(moment))
                    .count();
            if (simultaneous >= schedule.bays()) {
                return false;
            }
        }
        return true;
    }

    /**
     * The offered slot that starts exactly at {@code startsAt}, if any.
     */
    public static Optional<Slot> find(List<Slot> slots, Instant startsAt) {
        return slots.stream().filter(slot -> slot.startsAt().equals(startsAt)).findFirst();
    }
}
