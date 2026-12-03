package ai.motoria.appointment.domain;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slot calculation in America/Costa_Rica (UTC-6 all year, no daylight saving), add-citas-y-compraventa design D5.
 */
class SlotCalculatorTest {

    private static final ZoneId COSTA_RICA = ZoneId.of("America/Costa_Rica");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 7);
    private static final DayOfWeek WEEKDAY = DAY.getDayOfWeek();
    private static final Instant LONG_AGO = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void slotsShouldBeTheIntersectionOfTheSellerAndTheSafePointInCostaRicaTime() {
        SlotCalculator.Rules rules = rules(List.of(window(9, 0, 12, 0)), Set.of(), List.of(window(8, 0, 11, 0)));

        List<TimeSlot> slots = SlotCalculator.offeredSlots(rules, DAY);

        assertEquals(2, slots.size());
        assertEquals(Instant.parse("2026-12-07T15:00:00Z"), slots.get(0).startsAt(), "09:00 in Costa Rica is 15:00 UTC");
        assertEquals(Instant.parse("2026-12-07T16:00:00Z"), slots.get(1).startsAt());
        assertEquals(Instant.parse("2026-12-07T17:00:00Z"), slots.get(1).endsAt());
    }

    @Test
    void slotsShouldFollowTheFixedGridFromMidnight() {
        SlotCalculator.Rules rules = rules(List.of(window(9, 30, 12, 0)), Set.of(), List.of(window(8, 0, 18, 0)));

        List<TimeSlot> slots = SlotCalculator.offeredSlots(rules, DAY);

        assertEquals(List.of(Instant.parse("2026-12-07T16:00:00Z"), Instant.parse("2026-12-07T17:00:00Z")),
                slots.stream().map(TimeSlot::startsAt).toList(), "09:30 starts at the next hour, 10:00");
        assertTrue(SlotCalculator.isOffered(rules, Instant.parse("2026-12-07T16:00:00Z"), LONG_AGO));
        assertFalse(SlotCalculator.isOffered(rules, Instant.parse("2026-12-07T15:30:00Z"), LONG_AGO),
                "a start off the grid is never offered");
    }

    @Test
    void aBlockedDateOrAnotherWeekdayShouldOfferNothing() {
        SlotCalculator.Rules blocked = rules(List.of(window(9, 0, 12, 0)), Set.of(DAY), List.of(window(8, 0, 18, 0)));
        assertTrue(SlotCalculator.offeredSlots(blocked, DAY).isEmpty());

        SlotCalculator.Rules open = rules(List.of(window(9, 0, 12, 0)), Set.of(), List.of(window(8, 0, 18, 0)));
        assertTrue(SlotCalculator.offeredSlots(open, DAY.plusDays(1)).isEmpty(), "no window on the next weekday");
        assertEquals(3, SlotCalculator.offeredSlots(open, DAY.plusDays(7)).size(), "same weekday next week");
    }

    @Test
    void freeSlotsShouldLeaveOutTakenSlotsAndThoseBeforeTheMinimumNotice() {
        SlotCalculator.Rules rules = rules(List.of(window(9, 0, 13, 0)), Set.of(), List.of(window(8, 0, 18, 0)));
        Instant nine = Instant.parse("2026-12-07T15:00:00Z");
        Instant ten = Instant.parse("2026-12-07T16:00:00Z");
        Instant eleven = Instant.parse("2026-12-07T17:00:00Z");
        Instant twelve = Instant.parse("2026-12-07T18:00:00Z");
        List<TimeSlot> taken = List.of(new TimeSlot(eleven, twelve));

        List<TimeSlot> free = SlotCalculator.freeSlots(rules, DAY, 1, ten, taken);

        assertEquals(List.of(ten, twelve), free.stream().map(TimeSlot::startsAt).toList(),
                "09:00 is too soon and 11:00 is taken");
        assertFalse(free.stream().anyMatch(slot -> slot.startsAt().equals(nine)));
    }

    @Test
    void overlappingWindowsShouldNotRepeatASlot() {
        SlotCalculator.Rules rules = rules(List.of(window(9, 0, 11, 0), window(10, 0, 12, 0)), Set.of(),
                List.of(window(8, 0, 18, 0)));

        assertEquals(3, SlotCalculator.offeredSlots(rules, DAY).size());
    }

    @Test
    void theAvailabilityRulesShouldRejectBadRangesOverlapsAndPastDates() {
        assertEquals(List.of(), AvailabilityRules.windowProblems(List.of(window(9, 0, 12, 0), window(13, 0, 15, 0))));
        assertTrue(AvailabilityRules.windowProblems(List.of(window(12, 0, 9, 0)))
                .contains("APPOINTMENT_WINDOW_RANGE_INVALID"));
        assertTrue(AvailabilityRules.windowProblems(List.of(window(9, 0, 12, 0), window(11, 0, 13, 0)))
                .contains("APPOINTMENT_WINDOW_OVERLAP"));
        assertTrue(AvailabilityRules.blockedDateProblems(List.of(DAY.minusDays(1)), DAY)
                .contains("APPOINTMENT_BLOCKED_DATE_INVALID"));
        assertEquals(List.of(), AvailabilityRules.blockedDateProblems(List.of(DAY, DAY.plusDays(30)), DAY));
    }

    private static SlotCalculator.Rules rules(List<WeeklyWindow> seller, Set<LocalDate> blocked,
                                              List<WeeklyWindow> point) {
        return new SlotCalculator.Rules(COSTA_RICA, Duration.ofMinutes(60), seller, blocked, point);
    }

    private static WeeklyWindow window(int fromHour, int fromMinute, int toHour, int toMinute) {
        return new WeeklyWindow(WEEKDAY, LocalTime.of(fromHour, fromMinute), LocalTime.of(toHour, toMinute));
    }
}
