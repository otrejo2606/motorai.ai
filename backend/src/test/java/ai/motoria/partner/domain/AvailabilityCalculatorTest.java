package ai.motoria.partner.domain;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Partner agenda (red-aliados "Agenda de sesiones") and quality metrics.
 */
class AvailabilityCalculatorTest {

    private static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 30);
    private static final Instant NOW = LocalDate.of(2026, 11, 23).atStartOfDay(ZONE).toInstant();
    private static final AvailabilityCalculator.Schedule SCHEDULE = new AvailabilityCalculator.Schedule(
            LocalTime.of(8, 0), LocalTime.of(12, 0), 60, 2, 5, List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY));

    @Test
    void slotsShouldCoverOpeningHoursWithTheBays() {
        List<AvailabilityCalculator.Slot> slots = AvailabilityCalculator.slots(SCHEDULE, MONDAY, ZONE, List.of(), NOW,
                Duration.ofHours(2));

        assertEquals(4, slots.size());
        assertTrue(slots.stream().allMatch(slot -> slot.remaining() == 2));
        assertEquals(MONDAY.atTime(8, 0).atZone(ZONE).toInstant(), slots.get(0).startsAt());
    }

    @Test
    void bookedSlotShouldLoseOneBay() {
        Instant eight = MONDAY.atTime(8, 0).atZone(ZONE).toInstant();
        List<AvailabilityCalculator.Slot> slots = AvailabilityCalculator.slots(SCHEDULE, MONDAY, ZONE,
                List.of(eight, eight), NOW, Duration.ofHours(2));

        assertEquals(0, AvailabilityCalculator.find(slots, eight).orElseThrow().remaining());
        assertEquals(2, slots.get(1).remaining());
    }

    @Test
    void fullDayShouldLeaveNoRemainingSlot() {
        Instant nine = MONDAY.atTime(9, 0).atZone(ZONE).toInstant();
        Instant ten = MONDAY.atTime(10, 0).atZone(ZONE).toInstant();
        List<AvailabilityCalculator.Slot> slots = AvailabilityCalculator.slots(SCHEDULE, MONDAY, ZONE,
                List.of(nine, nine, ten, ten, ten), NOW, Duration.ofHours(2));

        assertTrue(slots.stream().allMatch(slot -> slot.remaining() == 0));
    }

    @Test
    void nonWorkingDayAndPastSlotsShouldNotBeOffered() {
        assertTrue(AvailabilityCalculator.slots(SCHEDULE, MONDAY.plusDays(5), ZONE, List.of(), NOW, Duration.ofHours(2))
                .isEmpty());
        Instant tenThirty = MONDAY.atTime(9, 30).atZone(ZONE).toInstant();
        List<AvailabilityCalculator.Slot> slots = AvailabilityCalculator.slots(SCHEDULE, MONDAY, ZONE, List.of(),
                tenThirty, Duration.ofHours(1));

        assertEquals(1, slots.size());
        assertEquals(MONDAY.atTime(11, 0).atZone(ZONE).toInstant(), slots.get(0).startsAt());
    }

    @Test
    void rejectedPhotosAboveTheThresholdShouldRaiseTheQualityAlert() {
        List<Appointment> appointments = List.of(completed(14, 4), completed(14, 3), completed(14, 2),
                completed(14, 3), completed(14, 4));

        PartnerQualityPolicy.Metrics metrics = PartnerQualityPolicy.evaluate(appointments, 0.15, 5);

        assertEquals(5, metrics.completedSessions());
        assertEquals(70, metrics.photosTotal());
        assertTrue(metrics.alert());
        assertTrue(!PartnerQualityPolicy.evaluate(appointments.subList(0, 4), 0.15, 5).alert());
    }

    private static Appointment completed(int total, int rejected) {
        Instant start = MONDAY.atTime(8, 0).atZone(ZONE).toInstant();
        Appointment appointment = Appointment.book(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), start, start.plusSeconds(3600),
                PartnerOffering.PHOTO_SESSION);
        appointment.checkIn(java.util.UUID.randomUUID(), start);
        appointment.complete(start.plusSeconds(2400));
        appointment.recordCaptureOutcome(total, rejected, false);
        return appointment;
    }

    // ---------- occupancy by interval (audit #3) ----------

    private static Instant at(int hour, int minute) {
        return MONDAY.atTime(hour, minute).atZone(ZONE).toInstant();
    }

    @Test
    void aServiceLongerThanOneSlotTakesABayInEverySlotItCovers() {
        // A three hour service that starts at 8:00 in a partner with one hour slots.
        List<AvailabilityCalculator.Busy> busy = List.of(new AvailabilityCalculator.Busy(at(8, 0), at(11, 0)),
                new AvailabilityCalculator.Busy(at(8, 0), at(11, 0)));

        List<AvailabilityCalculator.Slot> slots = AvailabilityCalculator.slotsFor(SCHEDULE, MONDAY, ZONE, busy, NOW,
                Duration.ofHours(2));

        assertEquals(0, AvailabilityCalculator.find(slots, at(8, 0)).orElseThrow().remaining());
        assertEquals(0, AvailabilityCalculator.find(slots, at(9, 0)).orElseThrow().remaining(), "still in the bay");
        assertEquals(0, AvailabilityCalculator.find(slots, at(10, 0)).orElseThrow().remaining(), "still in the bay");
        assertEquals(2, AvailabilityCalculator.find(slots, at(11, 0)).orElseThrow().remaining());
    }

    @Test
    void anInspectionSessionStillTakesOnlyItsSlot() {
        List<AvailabilityCalculator.Slot> slots = AvailabilityCalculator.slotsFor(SCHEDULE, MONDAY, ZONE,
                List.of(new AvailabilityCalculator.Busy(at(9, 0), at(10, 0))), NOW, Duration.ofHours(2));

        assertEquals(2, AvailabilityCalculator.find(slots, at(8, 0)).orElseThrow().remaining());
        assertEquals(1, AvailabilityCalculator.find(slots, at(9, 0)).orElseThrow().remaining());
        assertEquals(2, AvailabilityCalculator.find(slots, at(10, 0)).orElseThrow().remaining());
    }

    @Test
    void aJobOfSeveralDaysKeepsItsBayTheFollowingDays() {
        Instant tuesdayNine = MONDAY.plusDays(1).atTime(9, 0).atZone(ZONE).toInstant();
        List<AvailabilityCalculator.Busy> busy = List.of(new AvailabilityCalculator.Busy(at(8, 0),
                at(8, 0).plus(Duration.ofDays(3))));

        List<AvailabilityCalculator.Slot> tuesday = AvailabilityCalculator.slotsFor(SCHEDULE, MONDAY.plusDays(1), ZONE,
                busy, NOW, Duration.ofHours(2));

        assertEquals(1, AvailabilityCalculator.find(tuesday, tuesdayNine).orElseThrow().remaining());
    }

    @Test
    void aServiceThatFitsInTheDayMustEndByClosing() {
        assertTrue(AvailabilityCalculator.endsByClosing(SCHEDULE, ZONE, at(9, 0), Duration.ofHours(3)), "ends at 12:00");
        assertFalse(AvailabilityCalculator.endsByClosing(SCHEDULE, ZONE, at(10, 0), Duration.ofHours(3)),
                "would end at 13:00, one hour after closing");
        assertFalse(AvailabilityCalculator.endsByClosing(SCHEDULE, ZONE, at(11, 0), Duration.ofMinutes(90)));
    }

    @Test
    void aJobLongerThanTheWorkingDayIsNotHeldToTheClosingTime() {
        assertTrue(AvailabilityCalculator.endsByClosing(SCHEDULE, ZONE, at(11, 0), Duration.ofDays(3)));
    }

    @Test
    void aBayMustBeFreeForTheWholeService() {
        // Two bays. One car from 9:00 to 11:00 and another from 10:00 to 12:00: between 10:00 and 11:00 both are taken.
        List<AvailabilityCalculator.Busy> busy = List.of(new AvailabilityCalculator.Busy(at(9, 0), at(11, 0)),
                new AvailabilityCalculator.Busy(at(10, 0), at(12, 0)));

        assertTrue(AvailabilityCalculator.bayFree(SCHEDULE, busy, at(8, 0), Duration.ofHours(2)), "8:00 to 10:00");
        assertFalse(AvailabilityCalculator.bayFree(SCHEDULE, busy, at(8, 0), Duration.ofHours(3)), "reaches 10:00-11:00");
        assertFalse(AvailabilityCalculator.bayFree(SCHEDULE, busy, at(10, 0), Duration.ofHours(1)));
        assertTrue(AvailabilityCalculator.bayFree(SCHEDULE, busy, at(11, 0), Duration.ofHours(1)), "one car left");
        // Two visits one after the other never take both bays at once.
        assertTrue(AvailabilityCalculator.bayFree(SCHEDULE, List.of(new AvailabilityCalculator.Busy(at(8, 0), at(9, 0)),
                new AvailabilityCalculator.Busy(at(9, 0), at(10, 0))), at(8, 0), Duration.ofHours(4)));
    }
}
