package ai.motoria.appointment.service;

import ai.motoria.appointment.domain.Appointment;
import ai.motoria.appointment.domain.Province;
import ai.motoria.appointment.domain.SafePoint;
import ai.motoria.appointment.domain.SlotCalculator;
import ai.motoria.appointment.domain.TimeSlot;
import ai.motoria.appointment.domain.WeeklyWindow;
import ai.motoria.appointment.dto.CreateAppointmentRequest;
import ai.motoria.appointment.event.AppointmentEventProducer;
import ai.motoria.appointment.exception.AppointmentErrorCodes;
import ai.motoria.appointment.repository.AppointmentRepository;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.security.CurrentUser;
import jakarta.persistence.PersistenceException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Booking of a visit (add-citas-y-compraventa, design D3, D5 and D6): a taken slot answers APPOINTMENT_SLOT_TAKEN with
 * other free slots, the unique indexes settle a race with the same code and alternatives (or APPOINTMENT_ALREADY_ACTIVE
 * when the same buyer raced twice), and only the parties see an appointment.
 */
class AppointmentServiceTest {

    private static final ZoneId COSTA_RICA = ZoneId.of("America/Costa_Rica");

    private final AppointmentRepository appointmentRepository = mock(AppointmentRepository.class);
    private final AvailabilityService availabilityService = mock(AvailabilityService.class);
    private final SafePointService safePointService = mock(SafePointService.class);
    private final SlotFinder slotFinder = mock(SlotFinder.class);
    private final AppointmentViews views = mock(AppointmentViews.class);
    private final AppointmentEventProducer events = mock(AppointmentEventProducer.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID buyerId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();
    private final UUID listingId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final LocalDate day = LocalDate.now(COSTA_RICA).plusDays(3);
    private final Instant ten = day.atTime(10, 0).atZone(COSTA_RICA).toInstant();
    private final SafePoint point = SafePoint.create("CR", "Punto Motoria Escazu", Province.SAN_JOSE, "Escazu",
            "Centro comercial, nivel 1", List.of(new WeeklyWindow(day.getDayOfWeek(), LocalTime.of(8, 0),
                    LocalTime.of(18, 0))), true);
    private AppointmentService service;

    @BeforeEach
    void setUp() {
        AppointmentSettings settings = new AppointmentSettings();
        settings.country = "CR";
        settings.zone = "America/Costa_Rica";
        settings.slotMinutes = 60;
        settings.horizonDays = 14;
        settings.minNoticeHours = 24;

        service = new AppointmentService();
        service.appointmentRepository = appointmentRepository;
        service.safePointService = safePointService;
        service.availabilityService = availabilityService;
        service.slotFinder = slotFinder;
        service.views = views;
        service.events = events;
        service.settings = settings;
        service.currentUser = currentUser;

        when(currentUser.id()).thenReturn(buyerId);
        when(availabilityService.publishedListing(listingId)).thenReturn(sale());
        when(availabilityService.activePoint(eq(point.getId()), any())).thenReturn(point);
        when(slotFinder.rules(listingId, point)).thenReturn(new SlotCalculator.Rules(COSTA_RICA,
                Duration.ofMinutes(60),
                List.of(new WeeklyWindow(day.getDayOfWeek(), LocalTime.of(9, 0), LocalTime.of(13, 0))),
                Set.of(), point.hours()));
    }

    @Test
    void aFreeSlotShouldBeRequestedAndPublishTheEvent() {
        when(slotFinder.occupied(eq(vehicleId), any(), any(), isNull())).thenReturn(List.of());

        service.request(new CreateAppointmentRequest(listingId, point.getId(), ten));

        verify(appointmentRepository).persistAndFlush(any(Appointment.class));
        verify(events).requested(any(Appointment.class));
    }

    @Test
    void aTakenSlotShouldAnswerSlotTakenWithOtherFreeSlots() {
        TimeSlot taken = new TimeSlot(ten, ten.plus(Duration.ofHours(1)));
        Instant eleven = ten.plus(Duration.ofHours(1));
        when(slotFinder.occupied(eq(vehicleId), any(), any(), isNull())).thenReturn(List.of(taken));
        when(slotFinder.freeSlots(eq(listingId), eq(vehicleId), eq(point), any(), isNull()))
                .thenReturn(List.of(new TimeSlot(eleven, eleven.plus(Duration.ofHours(1)))));

        MotoriaException error = assertThrows(MotoriaException.class,
                () -> service.request(new CreateAppointmentRequest(listingId, point.getId(), ten)));

        assertEquals(AppointmentErrorCodes.APPOINTMENT_SLOT_TAKEN, error.getCode());
        assertEquals(409, error.getStatus());
        assertEquals(List.of(eleven.toString()), error.getDetails(), "the buyer sees other free slots");
        verify(appointmentRepository, never()).persistAndFlush(any(Appointment.class));
    }

    @Test
    void aRaceLostOnTheSlotIndexShouldAnswerSlotTakenWithAlternativesComputedBeforeSaving() {
        Instant eleven = ten.plus(Duration.ofHours(1));
        when(slotFinder.occupied(eq(vehicleId), any(), any(), isNull())).thenReturn(List.of());
        when(slotFinder.freeSlots(eq(listingId), eq(vehicleId), eq(point), any(), isNull())).thenReturn(List.of(
                new TimeSlot(ten, eleven), new TimeSlot(eleven, eleven.plus(Duration.ofHours(1)))));
        doThrow(new PersistenceException(new ConstraintViolationException("duplicate key",
                new SQLException("duplicate key", "23505"), "ux_appointment_vehicle_slot")))
                .when(appointmentRepository).persistAndFlush(any(Appointment.class));

        MotoriaException error = assertThrows(MotoriaException.class,
                () -> service.request(new CreateAppointmentRequest(listingId, point.getId(), ten)));

        assertEquals(AppointmentErrorCodes.APPOINTMENT_SLOT_TAKEN, error.getCode());
        assertEquals(List.of(eleven.toString()), error.getDetails(),
                "the alternatives come from before saving and leave out the slot that was lost");
        verify(events, never()).requested(any());
    }

    @Test
    void aRaceOfTheSameBuyerTwiceShouldAnswerAlreadyActive() {
        when(slotFinder.occupied(eq(vehicleId), any(), any(), isNull())).thenReturn(List.of());
        doThrow(new PersistenceException(new ConstraintViolationException("duplicate key",
                new SQLException("duplicate key", "23505"), "ux_appointment_listing_buyer_active")))
                .when(appointmentRepository).persistAndFlush(any(Appointment.class));

        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> service.request(new CreateAppointmentRequest(listingId, point.getId(), ten)));

        assertEquals(AppointmentErrorCodes.APPOINTMENT_ALREADY_ACTIVE, error.getCode());
        verify(events, never()).requested(any());
    }

    @Test
    void aRaceWithoutConstraintNameShouldStillAnswerSlotTaken() {
        when(slotFinder.occupied(eq(vehicleId), any(), any(), isNull())).thenReturn(List.of());
        doThrow(new PersistenceException(new SQLException("duplicate key", "23505")))
                .when(appointmentRepository).persistAndFlush(any(Appointment.class));

        MotoriaException error = assertThrows(MotoriaException.class,
                () -> service.request(new CreateAppointmentRequest(listingId, point.getId(), ten)));

        assertEquals(AppointmentErrorCodes.APPOINTMENT_SLOT_TAKEN, error.getCode());
    }

    @Test
    void aSlotOutsideTheAvailabilityShouldBeRejected() {
        Instant evening = day.atTime(16, 0).atZone(COSTA_RICA).toInstant();

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.request(new CreateAppointmentRequest(listingId, point.getId(), evening)));

        assertEquals(AppointmentErrorCodes.APPOINTMENT_SLOT_UNAVAILABLE, error.getCode());
    }

    @Test
    void theSellerShouldNotBookTheirOwnListing() {
        when(currentUser.id()).thenReturn(sellerId);

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.request(new CreateAppointmentRequest(listingId, point.getId(), ten)));

        assertEquals(AppointmentErrorCodes.APPOINTMENT_OWN_LISTING, error.getCode());
    }

    @Test
    void aSecondActiveAppointmentForTheSameListingShouldBeRejected() {
        when(appointmentRepository.buyerHasActive(listingId, buyerId)).thenReturn(true);

        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> service.request(new CreateAppointmentRequest(listingId, point.getId(), ten)));

        assertEquals(AppointmentErrorCodes.APPOINTMENT_ALREADY_ACTIVE, error.getCode());
    }

    @Test
    void someoneWhoIsNotAPartyShouldGetNotFound() {
        Appointment appointment = Appointment.request(listingId, vehicleId, sellerId, UUID.randomUUID(), point.getId(),
                new TimeSlot(ten, ten.plus(Duration.ofHours(1))), "buyer", Instant.now());
        when(appointmentRepository.findByIdOptional(appointment.getId())).thenReturn(Optional.of(appointment));

        NotFoundException error = assertThrows(NotFoundException.class, () -> service.get(appointment.getId()));

        assertEquals(AppointmentErrorCodes.APPOINTMENT_NOT_FOUND, error.getCode());
    }

    @Test
    void onlyTheBuyerShouldAcceptAProposal() {
        Appointment appointment = Appointment.request(listingId, vehicleId, buyerId, UUID.randomUUID(), point.getId(),
                new TimeSlot(ten, ten.plus(Duration.ofHours(1))), "buyer", Instant.now());
        Instant eleven = ten.plus(Duration.ofHours(1));
        appointment.proposeReschedule(new TimeSlot(eleven, eleven.plus(Duration.ofHours(1))), "operator",
                Instant.now());
        when(appointmentRepository.findByIdOptional(appointment.getId())).thenReturn(Optional.of(appointment));

        assertThrows(NotFoundException.class, () -> service.acceptReschedule(appointment.getId()),
                "here the current user is the seller of the appointment");
        assertTrue(appointment.getStatus().isActive());
    }

    private ListingSaleSnapshot sale() {
        return new ListingSaleSnapshot(listingId, sellerId, vehicleId, "CR", ListingStatus.PUBLISHED, "Toyota Corolla 2020",
                "Toyota", "Corolla", 2020, new BigDecimal("12500000.00"), "CRC", false, null);
    }
}
