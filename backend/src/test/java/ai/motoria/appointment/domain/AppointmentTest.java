package ai.motoria.appointment.domain;

import ai.motoria.appointment.exception.AppointmentErrorCodes;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Transitions of an appointment (add-citas-y-compraventa, design D3): every invalid one answers
 * APPOINTMENT_INVALID_TRANSITION, and the contact is shared only while CONFIRMED or COMPLETED.
 */
class AppointmentTest {

    private static final Instant NOW = Instant.parse("2026-12-01T15:00:00Z");
    private static final Instant START = Instant.parse("2026-12-03T15:00:00Z");
    private final UUID sellerId = UUID.randomUUID();
    private final UUID buyerId = UUID.randomUUID();

    @Test
    void aRequestShouldStartRequestedWithoutSharingContact() {
        Appointment appointment = requested();

        assertEquals(AppointmentStatus.REQUESTED, appointment.getStatus());
        assertTrue(appointment.getStatus().isActive());
        assertFalse(appointment.sharesContact(), "no phone nor e-mail before Motoria confirms");
        assertTrue(appointment.isParty(buyerId));
        assertTrue(appointment.isParty(sellerId));
        assertFalse(appointment.isParty(UUID.randomUUID()));
    }

    @Test
    void theSellerShouldNotBookTheirOwnVehicle() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> Appointment.request(UUID.randomUUID(), UUID.randomUUID(), sellerId, sellerId, UUID.randomUUID(),
                        slot(START), "seller", NOW));
        assertEquals(AppointmentErrorCodes.APPOINTMENT_OWN_LISTING, error.getCode());
    }

    @Test
    void confirmingShouldShareTheContact() {
        Appointment appointment = requested();

        appointment.confirm("operator", NOW);

        assertEquals(AppointmentStatus.CONFIRMED, appointment.getStatus());
        assertEquals(NOW, appointment.getConfirmedAt());
        assertTrue(appointment.sharesContact());
    }

    @Test
    void aConfirmedAppointmentCannotBeConfirmedAgain() {
        Appointment appointment = requested();
        appointment.confirm("operator", NOW);

        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> appointment.confirm("operator", NOW));
        assertEquals(AppointmentErrorCodes.APPOINTMENT_INVALID_TRANSITION, error.getCode());
    }

    @Test
    void acceptingAProposalShouldMoveTheVisitToTheProposedSlotAndConfirmIt() {
        Appointment appointment = requested();
        Instant other = START.plus(Duration.ofHours(2));

        appointment.proposeReschedule(slot(other), "operator", NOW);
        assertEquals(AppointmentStatus.RESCHEDULE_PROPOSED, appointment.getStatus());
        assertEquals(other, appointment.getProposedStartsAt());
        assertFalse(appointment.sharesContact());
        assertTrue(appointment.occupies(slot(START)), "the current slot stays held while the proposal is open");
        assertTrue(appointment.occupies(slot(other)), "the proposed slot is held too");

        appointment.acceptReschedule("buyer", NOW);

        assertEquals(AppointmentStatus.CONFIRMED, appointment.getStatus());
        assertEquals(other, appointment.getStartsAt());
        assertNull(appointment.getProposedStartsAt());
        assertFalse(appointment.occupies(slot(START)));
    }

    @Test
    void acceptingWithoutAProposalShouldFail() {
        Appointment appointment = requested();

        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> appointment.acceptReschedule("buyer", NOW));
        assertEquals(AppointmentErrorCodes.APPOINTMENT_INVALID_TRANSITION, error.getCode());
    }

    @Test
    void eachPartyShouldCancelWithItsOwnStatusAndMotoriaNeedsAReason() {
        Appointment byBuyer = requested();
        byBuyer.cancel(AppointmentActor.BUYER, "  ", "buyer", NOW);
        assertEquals(AppointmentStatus.CANCELLED_BY_BUYER, byBuyer.getStatus());
        assertNull(byBuyer.getCancellationReason());
        assertFalse(byBuyer.occupies(slot(START)), "a cancelled visit frees the slot");

        Appointment bySeller = requested();
        bySeller.cancel(AppointmentActor.SELLER, "Ya lo vendi", "seller", NOW);
        assertEquals(AppointmentStatus.CANCELLED_BY_SELLER, bySeller.getStatus());

        Appointment byMotoria = requested();
        InvalidRequestException error = assertThrows(InvalidRequestException.class,
                () -> byMotoria.cancel(AppointmentActor.MOTORIA, null, "operator", NOW));
        assertEquals(AppointmentErrorCodes.APPOINTMENT_REASON_REQUIRED, error.getCode());
        byMotoria.cancel(AppointmentActor.MOTORIA, "Punto cerrado", "operator", NOW);
        assertEquals(AppointmentStatus.CANCELLED_BY_MOTORIA, byMotoria.getStatus());
    }

    @Test
    void aCancelledAppointmentShouldNotMoveAgain() {
        Appointment appointment = requested();
        appointment.cancel(AppointmentActor.BUYER, null, "buyer", NOW);

        assertThrows(InvalidStateException.class, () -> appointment.confirm("operator", NOW));
        assertThrows(InvalidStateException.class,
                () -> appointment.cancel(AppointmentActor.SELLER, null, "seller", NOW));
        assertThrows(InvalidStateException.class,
                () -> appointment.proposeReschedule(slot(START.plus(Duration.ofHours(1))), "operator", NOW));
    }

    @Test
    void completedAndNoShowNeedAConfirmedVisitThatAlreadyStarted() {
        Appointment requested = requested();
        assertThrows(InvalidStateException.class, () -> requested.complete("operator", START.plusSeconds(60)));

        Appointment early = requested();
        early.confirm("operator", NOW);
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> early.complete("operator", NOW));
        assertEquals(AppointmentErrorCodes.APPOINTMENT_NOT_STARTED, error.getCode());

        early.complete("operator", START.plusSeconds(60));
        assertEquals(AppointmentStatus.COMPLETED, early.getStatus());
        assertTrue(early.sharesContact());
        assertThrows(InvalidStateException.class, () -> early.markNoShow("operator", START.plusSeconds(120)));

        Appointment missed = requested();
        missed.confirm("operator", NOW);
        missed.markNoShow("operator", START.plusSeconds(60));
        assertEquals(AppointmentStatus.NO_SHOW, missed.getStatus());
        assertFalse(missed.sharesContact());
    }

    @Test
    void theStatusTableShouldOnlyAllowTheDesignedMoves() {
        assertTrue(AppointmentStatus.REQUESTED.canMoveTo(AppointmentStatus.CONFIRMED));
        assertFalse(AppointmentStatus.REQUESTED.canMoveTo(AppointmentStatus.COMPLETED));
        assertFalse(AppointmentStatus.RESCHEDULE_PROPOSED.canMoveTo(AppointmentStatus.NO_SHOW));
        assertTrue(AppointmentStatus.CONFIRMED.canMoveTo(AppointmentStatus.RESCHEDULE_PROPOSED));
        for (AppointmentStatus target : AppointmentStatus.values()) {
            assertFalse(AppointmentStatus.COMPLETED.canMoveTo(target));
            assertFalse(AppointmentStatus.NO_SHOW.canMoveTo(target));
            assertFalse(AppointmentStatus.CANCELLED_BY_MOTORIA.canMoveTo(target));
        }
    }

    private Appointment requested() {
        return Appointment.request(UUID.randomUUID(), UUID.randomUUID(), sellerId, buyerId, UUID.randomUUID(),
                slot(START), "buyer", NOW);
    }

    private static TimeSlot slot(Instant start) {
        return new TimeSlot(start, start.plus(Duration.ofHours(1)));
    }
}
