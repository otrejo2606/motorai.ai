package ai.motoria.partner.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.PartnerAgendaPort;
import ai.motoria.common.port.ServiceBookingLoadPort;
import ai.motoria.partner.domain.Appointment;
import ai.motoria.partner.domain.Partner;
import ai.motoria.partner.exception.PartnerErrorCodes;
import ai.motoria.partner.repository.AppointmentRepository;
import ai.motoria.partner.repository.PartnerRepository;
import jakarta.enterprise.inject.Instance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Audit #3: a car service holds a bay from its start to its end. A partner with one bay and one hour slots, open from
 * 8:00 to 17:00.
 */
class PartnerAgendaPortAdapterTest {

    private static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");
    private final LocalDate day = LocalDate.now(ZONE).plusDays(3);
    private final UUID partnerId = UUID.randomUUID();
    private final PartnerAgendaPortAdapter adapter = new PartnerAgendaPortAdapter();
    private final List<ServiceBookingLoadPort.Interval> serviceBookings = new ArrayList<>();
    private final List<Appointment> appointments = new ArrayList<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        Partner partner = mock(Partner.class);
        when(partner.getId()).thenReturn(partnerId);
        when(partner.isActive()).thenReturn(true);
        when(partner.getOpeningTime()).thenReturn(LocalTime.of(8, 0));
        when(partner.getClosingTime()).thenReturn(LocalTime.of(17, 0));
        when(partner.getSlotMinutes()).thenReturn(60);
        when(partner.getBays()).thenReturn(1);
        when(partner.getDailyCapacity()).thenReturn(20);
        when(partner.getWorkingDayList()).thenReturn(List.of(DayOfWeek.values()));
        PartnerSettings settings = mock(PartnerSettings.class);
        when(settings.zone()).thenReturn(ZONE);
        when(settings.minLead()).thenReturn(Duration.ofHours(2));
        when(settings.maxDaysAhead()).thenReturn(30);
        PartnerDirectoryService directory = new PartnerDirectoryService();
        directory.partnerRepository = mock(PartnerRepository.class);
        directory.appointmentRepository = mock(AppointmentRepository.class);
        directory.settings = settings;
        when(directory.appointmentRepository.activeOverlapping(any(), any(), any())).thenAnswer(call -> {
            Instant from = call.getArgument(1);
            Instant to = call.getArgument(2);
            return appointments.stream().filter(a -> a.getStartsAt().isBefore(to) && a.getEndsAt().isAfter(from)).toList();
        });
        ServiceBookingLoadPort load = (id, from, to) -> serviceBookings.stream()
                .filter(interval -> interval.startsAt().isBefore(to) && interval.endsAt().isAfter(from)).toList();
        directory.serviceBookings = mock(Instance.class);
        doAnswer(call -> {
            ((Consumer<ServiceBookingLoadPort>) call.getArgument(0)).accept(load);
            return null;
        }).when(directory.serviceBookings).forEach(any());
        adapter.partnerRepository = mock(PartnerRepository.class);
        adapter.directory = directory;
        adapter.settings = settings;
        when(adapter.partnerRepository.findForBooking(partnerId)).thenReturn(Optional.of(partner));
        when(adapter.partnerRepository.findByIdOptional(partnerId)).thenReturn(Optional.of(partner));
    }

    private Instant at(int hour) {
        return day.atTime(hour, 0).atZone(ZONE).toInstant();
    }

    private void booked(int fromHour, int toHour) {
        serviceBookings.add(new ServiceBookingLoadPort.Interval(at(fromHour), at(toHour)));
    }

    /** The next slot of a card is one the availability offers for a service of that length. */
    @Test
    void theNextFreeSlotIsOneWhereTheWholeServiceFits() {
        LocalDate today = LocalDate.now(ZONE);
        // The only bay is taken every day but the last hours of `day`: 15:00 to 17:00 are free.
        for (LocalDate date = today; !date.isAfter(day.plusDays(40)); date = date.plusDays(1)) {
            Instant open = date.atTime(8, 0).atZone(ZONE).toInstant();
            serviceBookings.add(new ServiceBookingLoadPort.Interval(open,
                    date.equals(day) ? at(15) : date.atTime(17, 0).atZone(ZONE).toInstant()));
        }

        assertEquals(at(15), adapter.nextFree(partnerId, Duration.ofHours(1)).orElseThrow().startsAt());
        assertEquals(at(15), adapter.nextFree(partnerId, Duration.ofHours(2)).orElseThrow().startsAt());
        assertEquals(Optional.empty(), adapter.nextFree(partnerId, Duration.ofHours(3)),
                "three hours from 15:00 would end after closing and 14:00 is taken");
        assertEquals(adapter.freeSlots(partnerId, day, Duration.ofHours(2)).get(0),
                adapter.nextFree(partnerId, Duration.ofHours(2)).orElseThrow(), "the same as the availability");
    }

    @Test
    void aSlotInsideAnotherServiceCannotBeReserved() {
        booked(9, 12);

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> adapter.reserve(partnerId, at(10), Duration.ofHours(1)));

        assertEquals(PartnerErrorCodes.PARTNER_SLOT_FULL, error.getCode());
    }

    @Test
    void aServiceThatWouldRunIntoTheNextBookingIsRefused() {
        booked(11, 12);

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> adapter.reserve(partnerId, at(9), Duration.ofHours(3)));

        assertEquals(PartnerErrorCodes.PARTNER_SLOT_FULL, error.getCode());
        assertEquals(at(9), adapter.reserve(partnerId, at(9), Duration.ofHours(2)).startsAt(), "it ends when the next starts");
    }

    @Test
    void aServiceThatWouldEndAfterClosingIsRefused() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> adapter.reserve(partnerId, at(16), Duration.ofHours(2)));

        assertEquals(PartnerErrorCodes.PARTNER_SLOT_UNAVAILABLE, error.getCode());
        assertEquals(at(15), adapter.reserve(partnerId, at(15), Duration.ofHours(2)).startsAt());
    }

    @Test
    void aJobOfSeveralDaysCanBeBookedAndHoldsItsBay() {
        assertEquals(at(8), adapter.reserve(partnerId, at(8), Duration.ofDays(3)).startsAt());

        serviceBookings.add(new ServiceBookingLoadPort.Interval(at(8), at(8).plus(Duration.ofDays(3))));
        Instant nextDay = day.plusDays(1).atTime(10, 0).atZone(ZONE).toInstant();
        assertThrows(BusinessRuleException.class, () -> adapter.reserve(partnerId, nextDay, Duration.ofHours(1)));
    }

    @Test
    void anInspectionSessionTakesItsSlotAsBefore() {
        Appointment session = mock(Appointment.class);
        when(session.getStartsAt()).thenReturn(at(10));
        when(session.getEndsAt()).thenReturn(at(11));
        appointments.add(session);

        assertThrows(BusinessRuleException.class, () -> adapter.reserve(partnerId, at(10), Duration.ofHours(1)));
        assertEquals(at(11), adapter.reserve(partnerId, at(11), Duration.ofHours(1)).startsAt());
        assertEquals(at(9), adapter.reserve(partnerId, at(9), Duration.ofHours(1)).startsAt());
    }

    @Test
    void onlyTheSlotsWhereTheWholeServiceFitsAreOffered() {
        booked(11, 13);

        List<Instant> starts = adapter.freeSlots(partnerId, day, Duration.ofHours(2)).stream()
                .map(PartnerAgendaPort.AgendaSlot::startsAt).toList();

        // 8:00 and 9:00 end by 11:00; 10:00 would run into the booking; 13:00 to 15:00 fit; 16:00 would end after closing.
        assertEquals(List.of(at(8), at(9), at(13), at(14), at(15)), starts);
    }
}
