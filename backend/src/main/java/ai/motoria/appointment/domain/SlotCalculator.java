package ai.motoria.appointment.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Free slots to see a vehicle (add-citas-y-compraventa, design D5), without framework dependencies so it is unit tested
 * directly. A slot is free when:
 * <ul>
 *     <li>it lies inside a weekly window of the seller and inside the opening hours of the safe point that day;</li>
 *     <li>its date (in the zone, America/Costa_Rica) is not blocked by the seller;</li>
 *     <li>it starts at or after {@code earliestStart} (now plus the minimum notice);</li>
 *     <li>no active appointment of the vehicle occupies it.</li>
 * </ul>
 * Slots follow a fixed grid: they start at multiples of the slot length counted from midnight, so two requests for the
 * same time are the same slot and the unique index of V14 on (vehicle, start) prevents double booking.
 */
public final class SlotCalculator {

    private SlotCalculator() {
    }

    /** Everything that decides the slots of one listing at one safe point. */
    public record Rules(
            ZoneId zone,
            Duration slotLength,
            List<WeeklyWindow> sellerWindows,
            Set<LocalDate> blockedDates,
            List<WeeklyWindow> safePointHours) {

        public Rules {
            Objects.requireNonNull(zone);
            Objects.requireNonNull(slotLength);
            if (slotLength.isZero() || slotLength.isNegative() || slotLength.toMinutes() > 24 * 60) {
                throw new IllegalArgumentException("Invalid slot length");
            }
            sellerWindows = List.copyOf(sellerWindows);
            blockedDates = Set.copyOf(blockedDates);
            safePointHours = List.copyOf(safePointHours);
        }
    }

    /**
     * Free slots from {@code from} (included) for {@code days} days, in time order.
     *
     * @param occupied slots held by the active appointments of the vehicle
     */
    public static List<TimeSlot> freeSlots(Rules rules, LocalDate from, int days, Instant earliestStart,
                                           Collection<TimeSlot> occupied) {
        List<TimeSlot> slots = new ArrayList<>();
        for (int offset = 0; offset < Math.max(days, 0); offset++) {
            for (TimeSlot slot : offeredSlots(rules, from.plusDays(offset))) {
                if (!slot.startsAt().isBefore(earliestStart) && isFree(slot, occupied)) {
                    slots.add(slot);
                }
            }
        }
        return slots;
    }

    /**
     * Slots the availability and the safe point offer on a date, whether taken or not (empty on a blocked date).
     */
    public static List<TimeSlot> offeredSlots(Rules rules, LocalDate date) {
        if (rules.blockedDates().contains(date)) {
            return List.of();
        }
        long step = rules.slotLength().toMinutes();
        TreeMap<Instant, TimeSlot> slots = new TreeMap<>();
        for (WeeklyWindow seller : rules.sellerWindows()) {
            if (seller.day() != date.getDayOfWeek()) {
                continue;
            }
            for (WeeklyWindow point : rules.safePointHours()) {
                if (point.day() != date.getDayOfWeek()) {
                    continue;
                }
                int start = Math.max(minutes(seller.startsAt()), minutes(point.startsAt()));
                int end = Math.min(minutes(seller.endsAt()), minutes(point.endsAt()));
                long first = ((start + step - 1) / step) * step;
                for (long minute = first; minute + step <= end; minute += step) {
                    ZonedDateTime begin = ZonedDateTime.of(date, LocalTime.MIDNIGHT.plusMinutes(minute), rules.zone());
                    Instant startsAt = begin.toInstant();
                    slots.putIfAbsent(startsAt, new TimeSlot(startsAt, begin.plusMinutes(step).toInstant()));
                }
            }
        }
        return new ArrayList<>(slots.values());
    }

    /** The exact slot is offered on its date (in the zone) and starts on or after {@code earliestStart}. */
    public static boolean isOffered(Rules rules, Instant startsAt, Instant earliestStart) {
        if (startsAt.isBefore(earliestStart)) {
            return false;
        }
        LocalDate date = startsAt.atZone(rules.zone()).toLocalDate();
        return offeredSlots(rules, date).stream().anyMatch(slot -> slot.startsAt().equals(startsAt));
    }

    public static boolean isFree(TimeSlot slot, Collection<TimeSlot> occupied) {
        return occupied.stream().noneMatch(slot::overlaps);
    }

    /** The slot that starts at {@code startsAt} with the configured length. */
    public static TimeSlot slotAt(Instant startsAt, Duration slotLength) {
        return new TimeSlot(startsAt, startsAt.plus(slotLength));
    }

    private static int minutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }
}
