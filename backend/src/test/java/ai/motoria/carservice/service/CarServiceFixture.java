package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.ServiceSettings;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.repository.CarServiceRepository;
import ai.motoria.carservice.repository.ServiceBookingRepository;
import ai.motoria.carservice.repository.ServiceSettingsRepository;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.PartnerAgendaPort;
import ai.motoria.common.port.SellerListingsPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.security.CurrentUser;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A {@link BookingService} with mocked collaborators, for the tests of add-servicios-carro. */
final class CarServiceFixture {

    static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");

    final UUID customer = UUID.randomUUID();
    final BookingService bookings = new BookingService();

    CarServiceFixture() {
        bookings.services = mock(CarServiceRepository.class);
        bookings.bookings = mock(ServiceBookingRepository.class);
        bookings.settingsRepository = mock(ServiceSettingsRepository.class);
        bookings.agenda = mock(PartnerAgendaPort.class);
        bookings.chargePort = mock(ChargePort.class);
        bookings.sellerListings = mock(SellerListingsPort.class);
        bookings.notifications = mock(NotificationPort.class);
        bookings.contacts = mock(UserContactPort.class);
        bookings.vehicles = mock(VehicleResolver.class);
        bookings.directory = mock(ServiceDirectory.class);
        bookings.currentUser = mock(CurrentUser.class);
        bookings.parts = mock(ai.motoria.common.port.PartsForServicesPort.class);
        bookings.clock = () -> NOW;
        when(bookings.currentUser.id()).thenReturn(customer);
        when(bookings.settingsRepository.current()).thenReturn(ServiceSettings.defaults());
        when(bookings.chargePort.available()).thenReturn(true);
        when(bookings.directory.partners(anyCollection())).thenReturn(Map.of());
        when(bookings.agenda.reserve(any(), any(), any())).thenAnswer(call -> {
            Instant start = call.getArgument(1);
            return new PartnerAgendaPort.AgendaSlot(start, start.plus(Duration.ofHours(1)), 1);
        });
        when(bookings.chargePort.open(any())).thenAnswer(call -> {
            ai.motoria.common.port.ChargeRequest request = call.getArgument(0);
            return new ChargeSnapshot(UUID.randomUUID(), ChargePurpose.CAR_SERVICE, request.referenceId(), "PENDING",
                    request.amount(), "CRC", "https://pagos.example/checkout", NOW.plus(Duration.ofMinutes(30)));
        });
    }

    void vehicle(VehicleSize size) {
        when(bookings.vehicles.resolve(any())).thenReturn(new VehicleResolver.Resolved(
                new ServiceViews.Vehicle("MANUAL", null, null, null, size == null ? null : size.name(), null, null,
                        null, null, false), size, null, null, "Montero Sport 2014", size != null));
    }

    static BigDecimal crc(long amount) {
        return new BigDecimal(amount).setScale(2);
    }
}
