package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.BookingStatus;
import ai.motoria.carservice.domain.CarServiceTestData;
import ai.motoria.carservice.domain.PriceBreakdown;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.PartsForServicesPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-servicios-carro: a purchase is confirmed all or nothing when its charge is paid. */
class CarServicePaymentsTest {

    private final CarServiceFixture fixture = new CarServiceFixture();
    private final CarServicePayments payments = new CarServicePayments();
    private final UUID purchase = UUID.randomUUID();
    private final UUID charge = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        payments.bookings = fixture.bookings.bookings;
        payments.parts = mock(PartsForServicesPort.class);
        payments.bookingService = fixture.bookings;
        payments.quoteService = mock(QuoteService.class);
        payments.clock = () -> CarServiceFixture.NOW;
        when(fixture.bookings.agenda.operatorsOf(any())).thenReturn(List.of());
    }

    @Test
    void itAnswersForCarServices() {
        assertEquals(ChargePurpose.CAR_SERVICE, payments.purpose());
    }

    @Test
    void aPaidPackConfirmsEveryBookingAndTheOrders() {
        ServiceBooking tint = booking(true);
        ServiceBooking ppf = booking(true);
        when(payments.bookings.ofReferenceForUpdate(purchase)).thenReturn(List.of(tint, ppf));
        when(payments.parts.paid(purchase, charge)).thenReturn(true);

        assertTrue(payments.onPaid(purchase, charge));

        assertEquals(BookingStatus.CONFIRMED, tint.getStatus());
        assertEquals(BookingStatus.CONFIRMED, ppf.getStatus());
    }

    @Test
    void ifTheOrdersCannotTakeThePaymentNothingIsConfirmedAndItIsRefunded() {
        ServiceBooking tint = booking(true);
        when(payments.bookings.ofReferenceForUpdate(purchase)).thenReturn(List.of(tint));
        when(payments.parts.paid(purchase, charge)).thenReturn(false);

        assertFalse(payments.onPaid(purchase, charge));

        assertEquals(BookingStatus.EXPIRED, tint.getStatus());
        verify(payments.parts).unpaid(purchase, charge);
    }

    @Test
    void anExpiredBookingRefusesALatePayment() {
        ServiceBooking late = booking(false);
        late.expire(CarServiceFixture.NOW.plus(Duration.ofHours(1)));
        when(payments.bookings.ofReferenceForUpdate(purchase)).thenReturn(List.of(late));
        assertFalse(payments.onPaid(purchase, charge));
        verify(payments.parts, never()).paid(any(), any());
    }

    @Test
    void anUnpaidChargeReleasesTheSlots() {
        ServiceBooking tint = booking(true);
        when(payments.bookings.ofReferenceForUpdate(purchase)).thenReturn(List.of(tint));
        payments.onUnpaid(purchase, charge);
        assertEquals(BookingStatus.EXPIRED, tint.getStatus());
        verify(payments.parts).unpaid(purchase, charge);
        verify(payments.quoteService).bookingUnpaid(tint);
    }

    private ServiceBooking booking(boolean withProducts) {
        ServiceBooking booking = ServiceBooking.hold(new ServiceBooking.Terms(fixture.customer,
                        CarServiceTestData.detailing(UUID.randomUUID()), VehicleSize.SUV, "Montero", null, null,
                        CarServiceFixture.NOW.plus(Duration.ofDays(3)), CarServiceFixture.NOW.plus(Duration.ofDays(3))
                        .plus(Duration.ofHours(3)), false, null, null, null),
                PriceBreakdown.of(new BigDecimal("48000"), BigDecimal.ZERO, new BigDecimal("10"), "PACK",
                        new BigDecimal("12")), new ServiceBooking.Origin(purchase, UUID.randomUUID(), null,
                        withProducts), CarServiceFixture.NOW.plus(Duration.ofMinutes(35)));
        booking.attachCharge(charge, CarServiceFixture.NOW.plus(Duration.ofMinutes(35)));
        return booking;
    }
}
