package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.CarServiceTestData;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.repository.ServiceBookingRepository;
import ai.motoria.common.port.PartnerAgendaPort;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The «next slot» of a card is asked for the duration of its service, with the calculation of the availability. */
class ServiceDirectoryTest {

    private final ServiceDirectory directory = new ServiceDirectory();
    private final UUID partner = UUID.randomUUID();
    private final Instant soon = Instant.parse("2026-12-23T14:00:00Z");
    private final Instant later = Instant.parse("2026-12-28T14:00:00Z");

    private void partnerWithAgenda() {
        directory.agenda = mock(PartnerAgendaPort.class);
        directory.bookings = mock(ServiceBookingRepository.class);
        when(directory.agenda.findAll(anyCollection())).thenReturn(List.of(new PartnerAgendaPort.PartnerCard(partner,
                "Taller", "WORKSHOP", "San José", "Calle 1", null, null, true)));
        when(directory.bookings.ratings(any())).thenReturn(Map.of());
        when(directory.agenda.nextFree(partner, Duration.ofMinutes(180))).thenReturn(Optional.of(
                new PartnerAgendaPort.AgendaSlot(soon, soon.plus(Duration.ofHours(1)), 1)));
        when(directory.agenda.nextFree(partner, Duration.ofMinutes(1440))).thenReturn(Optional.of(
                new PartnerAgendaPort.AgendaSlot(later, later.plus(Duration.ofHours(1)), 1)));
        when(directory.agenda.nextFree(partner, Duration.ofMinutes(90))).thenReturn(Optional.empty());
    }

    @Test
    void eachCardShowsTheNextSlotWhereItsOwnServiceFits() {
        partnerWithAgenda();
        CarService detailing = CarServiceTestData.detailing(partner);
        CarService another = CarServiceTestData.detailing(partner);
        CarService paint = CarServiceTestData.bodyPaint(partner);
        CarService wash = CarServiceTestData.mobileWash(partner);

        List<ServiceViews.ServiceCard> cards = directory.cards(List.of(detailing, another, paint, wash),
                new ServiceDirectory.Context(VehicleSize.SUV, null, true, null, false));

        assertEquals(soon, cards.get(0).nextSlot());
        assertEquals(soon, cards.get(1).nextSlot());
        assertEquals(later, cards.get(2).nextSlot(), "a job of a whole day does not fit in the first free hour");
        assertNull(cards.get(3).nextSlot());
        verify(directory.agenda, times(1)).nextFree(partner, Duration.ofMinutes(180));
        verify(directory.agenda, times(1)).nextFree(partner, Duration.ofMinutes(90));
    }

    @Test
    void theAgendaIsNotAskedWhenTheNextSlotIsNotWanted() {
        partnerWithAgenda();

        List<ServiceViews.ServiceCard> cards = directory.cards(List.of(CarServiceTestData.detailing(partner)),
                ServiceDirectory.Context.of(VehicleSize.SUV));

        assertNull(cards.get(0).nextSlot());
        verify(directory.agenda, never()).nextFree(any(), any());
    }
}
