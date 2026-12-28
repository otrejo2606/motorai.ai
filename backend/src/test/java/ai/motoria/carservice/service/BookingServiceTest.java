package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.BookingStatus;
import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.CarServiceTestData;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargeRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-servicios-carro: booking a service charges the price of the vehicle size, computed by the server. */
class BookingServiceTest {

    private final CarServiceFixture fixture = new CarServiceFixture();
    private final BookingService service = fixture.bookings;
    private final UUID partner = UUID.randomUUID();
    private final Instant start = CarServiceFixture.NOW.plus(Duration.ofDays(3));

    @Test
    void theCustomerPaysThePriceOfTheSizeOfTheirCar() {
        CarService detailing = CarServiceTestData.detailing(partner);
        when(service.services.findById(detailing.getId())).thenReturn(detailing);
        fixture.vehicle(VehicleSize.LARGE);

        ServiceViews.Booking booking = service.book(new ServiceRequests.Book(detailing.getId(), start, null, false,
                null));

        assertEquals(CarServiceFixture.crc(55000), booking.total());
        ArgumentCaptor<ChargeRequest> charge = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(service.chargePort).open(charge.capture());
        assertEquals(CarServiceFixture.crc(55000), charge.getValue().amount());
        assertEquals(fixture.customer, charge.getValue().payerId());
        // The agenda is asked for the whole service, not only for the slot where it starts (audit #3).
        verify(service.agenda).reserve(partner, start, Duration.ofMinutes(detailing.getDurationMinutes()));
        verify(service.bookings).flush();
    }

    @Test
    void withoutASizeThereIsNoPrice() {
        CarService detailing = CarServiceTestData.detailing(partner);
        when(service.services.findById(detailing.getId())).thenReturn(detailing);
        fixture.vehicle(null);
        InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> service.book(
                new ServiceRequests.Book(detailing.getId(), start, null, false, null)));
        assertEquals(CarServiceErrorCodes.SERVICES_SIZE_REQUIRED, error.getCode());
        verify(service.chargePort, never()).open(any());
    }

    @Test
    void aSellerWithAPublishedListingGetsTheDiscountPaidByMotoria() {
        CarService detailing = CarServiceTestData.detailing(partner);
        when(service.services.findById(detailing.getId())).thenReturn(detailing);
        when(service.sellerListings.hasPublishedListing(fixture.customer)).thenReturn(true);
        fixture.vehicle(VehicleSize.SUV);

        service.book(new ServiceRequests.Book(detailing.getId(), start, null, false, null));

        ArgumentCaptor<ServiceBooking> saved = ArgumentCaptor.forClass(ServiceBooking.class);
        verify(service.bookings).persist(saved.capture());
        ServiceBooking booking = saved.getValue();
        assertEquals(CarServiceFixture.crc(4800), booking.getDiscount());
        assertEquals("SELLER", booking.getDiscountReason());
        assertEquals(CarServiceFixture.crc(43200), booking.getTotal());
        // The partner receives the same as without the discount: 48 000 - 12 %.
        assertEquals(CarServiceFixture.crc(42240), booking.getPartnerPayout());
        assertEquals(CarServiceFixture.crc(960), booking.getCommission());
    }

    @Test
    void theSellerDiscountIsOnlyForDetailing() {
        CarService tint = CarService.create(partner, CarServiceTestData.data(
                ai.motoria.carservice.domain.ServiceCategory.TINT_PPF,
                CarServiceTestData.prices(95000, 110000, 130000, 150000, 165000)));
        when(service.services.findById(tint.getId())).thenReturn(tint);
        when(service.sellerListings.hasPublishedListing(fixture.customer)).thenReturn(true);
        fixture.vehicle(VehicleSize.SUV);
        ServiceViews.Booking booking = service.book(new ServiceRequests.Book(tint.getId(), start, null, false, null));
        assertEquals(CarServiceFixture.crc(130000), booking.total());
        assertNull(booking.discountReason());
    }

    @Test
    void atTheCustomersPlaceAddsTheSurchargeOnlyIfOffered() {
        CarService wash = CarServiceTestData.mobileWash(partner);
        CarService detailing = CarServiceTestData.detailing(partner);
        when(service.services.findById(wash.getId())).thenReturn(wash);
        when(service.services.findById(detailing.getId())).thenReturn(detailing);
        fixture.vehicle(VehicleSize.SUV);
        ServiceViews.Booking booking = service.book(new ServiceRequests.Book(wash.getId(), start, null, true,
                "Oficina en Escazú"));
        assertEquals(CarServiceFixture.crc(34000), booking.total());
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.book(
                new ServiceRequests.Book(detailing.getId(), start, null, true, "Casa")));
        assertEquals(CarServiceErrorCodes.SERVICES_MOBILE_NOT_OFFERED, error.getCode());
    }

    @Test
    void aSlotThatIsGoneChargesNothing() {
        CarService detailing = CarServiceTestData.detailing(partner);
        when(service.services.findById(detailing.getId())).thenReturn(detailing);
        fixture.vehicle(VehicleSize.SUV);
        org.mockito.Mockito.doThrow(new InvalidStateException("PARTNER_SLOT_FULL", "full")).when(service.agenda)
                .reserve(eq(partner), any(), any());
        assertThrows(MotoriaException.class, () -> service.book(new ServiceRequests.Book(detailing.getId(), start,
                null, false, null)));
        verify(service.chargePort, never()).open(any());
        verify(service.bookings, never()).persist(any(ServiceBooking.class));
    }

    @Test
    void aQuotedServiceIsNotBookedDirectly() {
        CarService bodyPaint = CarServiceTestData.bodyPaint(partner);
        when(service.services.findById(bodyPaint.getId())).thenReturn(bodyPaint);
        fixture.vehicle(VehicleSize.SUV);
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.book(
                new ServiceRequests.Book(bodyPaint.getId(), start, null, false, null)));
        assertEquals(CarServiceErrorCodes.SERVICES_QUOTE_ONLY, error.getCode());
    }

    @Test
    void withoutOnlinePaymentNothingIsHeld() {
        CarService detailing = CarServiceTestData.detailing(partner);
        when(service.services.findById(detailing.getId())).thenReturn(detailing);
        when(service.chargePort.available()).thenReturn(false);
        fixture.vehicle(VehicleSize.SUV);
        InvalidStateException error = assertThrows(InvalidStateException.class, () -> service.book(
                new ServiceRequests.Book(detailing.getId(), start, null, false, null)));
        assertEquals(CarServiceErrorCodes.SERVICES_PAYMENT_UNAVAILABLE, error.getCode());
        verify(service.agenda, never()).reserve(any(), any(), any());
    }

    @Test
    void anotherPersonsBookingIsNotFound() {
        ServiceBooking booking = booking(UUID.randomUUID());
        when(service.bookings.findById(booking.getId())).thenReturn(booking);
        assertThrows(NotFoundException.class, () -> service.mineOne(booking.getId()));
        assertThrows(NotFoundException.class, () -> service.cancelMine(booking.getId(), null));
        assertThrows(NotFoundException.class, () -> service.rate(booking.getId(), 5, null));
    }

    /** Audit #4: a refund the payment module refuses does not undo the cancellation. */
    @Test
    void aRefundTheChargeRefusesDoesNotUndoTheCancellation() {
        ServiceBooking booking = booking(fixture.customer);
        UUID charge = UUID.randomUUID();
        booking.attachCharge(charge, CarServiceFixture.NOW);
        booking.markPaid(CarServiceFixture.NOW.minus(Duration.ofHours(1)));
        when(service.bookings.findById(booking.getId())).thenReturn(booking);
        when(service.agenda.operatorsOf(any())).thenReturn(List.of());
        when(service.chargePort.refundPaid(eq(charge), any(String.class))).thenThrow(
                new ai.motoria.common.exception.InvalidStateException("PAYMENT_CHARGE_INVALID_STATE", "refused"));

        service.cancelMine(booking.getId(), "Cambio de planes");

        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertTrue(booking.isRefundRequested(), "the refund stays flagged for the manual review");
    }

    /** A failure that is not a refusal of the refund (the database, a bug) is not swallowed: nothing is half done. */
    @Test
    void aFailureThatIsNotARefusalOfTheRefundFailsTheCancellation() {
        ServiceBooking booking = booking(fixture.customer);
        UUID charge = UUID.randomUUID();
        booking.attachCharge(charge, CarServiceFixture.NOW);
        booking.markPaid(CarServiceFixture.NOW.minus(Duration.ofHours(1)));
        when(service.bookings.findById(booking.getId())).thenReturn(booking);
        when(service.agenda.operatorsOf(any())).thenReturn(List.of());
        when(service.chargePort.refundPaid(eq(charge), any(String.class))).thenThrow(
                new jakarta.persistence.PersistenceException("connection lost"));

        assertThrows(jakarta.persistence.PersistenceException.class,
                () -> service.cancelMine(booking.getId(), "Cambio de planes"));
    }

    @Test
    void aPaidBookingIsRefundedWhenCancelledInTime() {
        ServiceBooking booking = booking(fixture.customer);
        UUID charge = UUID.randomUUID();
        booking.attachCharge(charge, CarServiceFixture.NOW);
        booking.markPaid(CarServiceFixture.NOW.minus(Duration.ofHours(1)));
        when(service.bookings.findById(booking.getId())).thenReturn(booking);
        when(service.agenda.operatorsOf(any())).thenReturn(List.of());

        service.cancelMine(booking.getId(), "Cambio de planes");

        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        verify(service.chargePort).refundPaid(eq(charge), any(String.class));
    }

    @Test
    void lateCancellationIsRefused() {
        ServiceBooking booking = booking(fixture.customer, CarServiceFixture.NOW.plus(Duration.ofHours(5)));
        booking.attachCharge(UUID.randomUUID(), CarServiceFixture.NOW);
        booking.markPaid(CarServiceFixture.NOW.minus(Duration.ofHours(1)));
        when(service.bookings.findById(booking.getId())).thenReturn(booking);
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.cancelMine(
                booking.getId(), null));
        assertEquals(CarServiceErrorCodes.SERVICES_CANCEL_TOO_LATE, error.getCode());
        verify(service.chargePort, never()).refundPaid(any(), any(String.class));
    }

    @Test
    void anOperatorOnlyActsOnTheBookingsOfItsPartners() {
        ServiceBooking booking = booking(fixture.customer);
        booking.attachCharge(UUID.randomUUID(), CarServiceFixture.NOW);
        booking.markPaid(CarServiceFixture.NOW);
        when(service.bookings.findById(booking.getId())).thenReturn(booking);
        when(service.agenda.partnersOfOperator(fixture.customer)).thenReturn(List.of(UUID.randomUUID()));
        assertThrows(NotFoundException.class, () -> service.partnerAction(booking.getId(), "complete"));
        when(service.agenda.partnersOfOperator(fixture.customer)).thenReturn(List.of(booking.getPartnerId()));
        assertThrows(InvalidStateException.class, () -> service.partnerAction(booking.getId(), "no-show"));
    }

    // ---------- audit S7: a booking is not completed before its appointment ----------

    @Test
    void aPartnerCannotCompleteABookingBeforeItsAppointment() {
        ServiceBooking booking = booking(fixture.customer, CarServiceFixture.NOW.plus(Duration.ofMinutes(1)));
        booking.attachCharge(UUID.randomUUID(), CarServiceFixture.NOW);
        booking.markPaid(CarServiceFixture.NOW);
        when(service.bookings.findById(booking.getId())).thenReturn(booking);
        when(service.agenda.partnersOfOperator(fixture.customer)).thenReturn(List.of(booking.getPartnerId()));

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.partnerAction(booking.getId(), "complete"));

        assertEquals(CarServiceErrorCodes.SERVICES_BOOKING_NOT_STARTED, error.getCode());
        assertTrue(error.getMessage().startsWith("Usted no puede marcar el servicio como terminado antes"));
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        verify(service.notifications, never()).notify(any(), any(), any(), any(), any());
    }

    @Test
    void aPartnerCompletesABookingFromTheStartOfItsAppointment() {
        ServiceBooking booking = booking(fixture.customer, CarServiceFixture.NOW);
        booking.attachCharge(UUID.randomUUID(), CarServiceFixture.NOW);
        booking.markPaid(CarServiceFixture.NOW.minus(Duration.ofDays(1)));
        when(service.bookings.findById(booking.getId())).thenReturn(booking);
        when(service.agenda.partnersOfOperator(fixture.customer)).thenReturn(List.of(booking.getPartnerId()));

        service.partnerAction(booking.getId(), "complete");

        assertEquals(BookingStatus.COMPLETED, booking.getStatus());
    }

    // ---------- audit S5: a size the customer declared is shown to the partner ----------

    @Test
    void aSizeDeclaredByHandIsFlaggedOnTheBookingForThePartner() {
        CarService detailing = CarServiceTestData.detailing(partner);
        when(service.services.findById(detailing.getId())).thenReturn(detailing);
        fixture.vehicle(VehicleSize.COMPACT);

        ServiceViews.Booking declared = service.book(new ServiceRequests.Book(detailing.getId(),
                CarServiceFixture.NOW.plus(Duration.ofDays(3)), new ServiceRequests.VehicleRef(null, null,
                VehicleSize.COMPACT), false, null));

        assertTrue(declared.sizeDeclaredByCustomer());

        when(service.vehicles.resolve(any())).thenReturn(new VehicleResolver.Resolved(null, VehicleSize.SUV,
                UUID.randomUUID(), null, "Montero Sport 2014", false));
        ServiceViews.Booking derived = service.book(new ServiceRequests.Book(detailing.getId(),
                CarServiceFixture.NOW.plus(Duration.ofDays(4)), new ServiceRequests.VehicleRef(UUID.randomUUID(), null,
                VehicleSize.COMPACT), false, null));

        assertFalse(derived.sizeDeclaredByCustomer());
        assertEquals(CarServiceFixture.crc(48000), derived.price(), "the price of the derived size");
    }

    // ---------- audit S6: cancelling part of a pack loses the discount of the rest ----------

    private ServiceBooking packBooking(UUID purchase, UUID kit, UUID charge, String price, int daysAhead) {
        CarService detailing = CarServiceTestData.detailing(partner);
        Instant startsAt = CarServiceFixture.NOW.plus(Duration.ofDays(daysAhead));
        ServiceBooking booking = ServiceBooking.hold(new ServiceBooking.Terms(fixture.customer, detailing,
                        VehicleSize.SUV, "Montero", null, null, startsAt, startsAt.plus(Duration.ofHours(3)), false,
                        null, null, null),
                ai.motoria.carservice.domain.PriceBreakdown.of(new BigDecimal(price), BigDecimal.ZERO,
                        new BigDecimal("10"), "PACK", new BigDecimal("12")),
                new ServiceBooking.Origin(purchase, kit, null, false), CarServiceFixture.NOW.plus(Duration.ofMinutes(30)));
        booking.attachCharge(charge, CarServiceFixture.NOW);
        booking.markPaid(CarServiceFixture.NOW.minus(Duration.ofHours(1)));
        when(service.bookings.findById(booking.getId())).thenReturn(booking);
        return booking;
    }

    @Test
    void cancellingAServiceOfAPackWithholdsTheDiscountTheRestLoses() {
        UUID purchase = UUID.randomUUID();
        UUID charge = UUID.randomUUID();
        ServiceBooking tint = packBooking(purchase, UUID.randomUUID(), charge, "130000", 3);
        ServiceBooking ppf = packBooking(purchase, tint.getKitId(), charge, "480000", 4);
        when(service.bookings.ofReferenceForUpdate(purchase)).thenReturn(List.of(tint, ppf));
        when(service.agenda.operatorsOf(any())).thenReturn(List.of());
        BigDecimal paid = tint.getTotal().add(ppf.getTotal());
        assertEquals(CarServiceFixture.crc(549000), paid, "117 000 + 432 000 with the 10 % of the pack");

        ServiceViews.Booking view = service.cancelMine(tint.getId(), "Ya no lo quiero");

        // Refund = paid − price without discount of what is left: 549 000 − 480 000.
        assertEquals(CarServiceFixture.crc(69000), view.refundAmount());
        assertEquals(CarServiceFixture.crc(48000), view.packDiscountLost());
        verify(service.chargePort).refundPaid(eq(charge), eq(CarServiceFixture.crc(69000)), any(String.class));
        assertEquals(CarServiceFixture.crc(480000), ppf.getTotal(), "the rest costs its price without the discount");
        assertEquals(0, ppf.getDiscount().signum());
        assertNull(ppf.getDiscountReason());
        assertEquals(ppf.getCommissionGross(), ppf.getCommission(), "Motoria no longer absorbs a discount");
        assertEquals(CarServiceFixture.crc(422400), ppf.getPartnerPayout(), "the partner receives the same");
        assertEquals(paid, view.refundAmount().add(ppf.getTotal()), "nothing is lost or invented");
        org.mockito.ArgumentCaptor<String> body = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(service.notifications).notify(eq(fixture.customer), any(), any(), body.capture(), any());
        assertTrue(body.getValue().contains("₡48000") && body.getValue().contains("₡69000"), body.getValue());

        // Cancelling the rest later gives back everything it now costs: in all, exactly what was paid.
        ServiceViews.Booking last = service.cancelMine(ppf.getId(), null);
        assertEquals(CarServiceFixture.crc(480000), last.refundAmount());
        assertEquals(0, last.packDiscountLost().signum());
        assertEquals(paid, view.refundAmount().add(last.refundAmount()));
    }

    @Test
    void theRefundOfAPackServiceIsNeverNegative() {
        UUID purchase = UUID.randomUUID();
        UUID charge = UUID.randomUUID();
        ServiceBooking small = packBooking(purchase, UUID.randomUUID(), charge, "20000", 3);
        ServiceBooking big = packBooking(purchase, small.getKitId(), charge, "480000", 4);
        when(service.bookings.ofReferenceForUpdate(purchase)).thenReturn(List.of(small, big));
        when(service.agenda.operatorsOf(any())).thenReturn(List.of());

        ServiceViews.Booking view = service.cancelMine(small.getId(), null);

        // It paid 18 000 and the rest loses 48 000: nothing is refunded and nothing more is owed.
        assertEquals(0, view.refundAmount().signum());
        assertEquals(CarServiceFixture.crc(18000), view.packDiscountLost());
        assertFalse(small.isRefundRequested());
        verify(service.chargePort, never()).refundPaid(any(), any(BigDecimal.class), any(String.class));
        assertEquals(CarServiceFixture.crc(30000), big.getDiscount(), "what could not be withheld stays as discount");
        assertEquals(CarServiceFixture.crc(450000), big.getTotal());
        assertEquals("PACK", big.getDiscountReason());
    }

    @Test
    void aServiceOfThePackAlreadyCancelledOrOfAnotherKindLosesNothing() {
        UUID purchase = UUID.randomUUID();
        UUID charge = UUID.randomUUID();
        // A product with its installation: one purchase, no pack and no discount.
        ServiceBooking installation = packBooking(purchase, null, charge, "55000", 3);
        when(service.agenda.operatorsOf(any())).thenReturn(List.of());

        ServiceViews.Booking view = service.cancelMine(installation.getId(), null);

        assertEquals(installation.getTotal(), view.refundAmount());
        assertEquals(0, view.packDiscountLost().signum());
        verify(service.bookings, never()).ofReferenceForUpdate(any());
        verify(service.chargePort).refundPaid(eq(charge), eq(installation.getTotal()), any(String.class));
    }

    private ServiceBooking booking(UUID customer) {
        return booking(customer, CarServiceFixture.NOW.plus(Duration.ofDays(3)));
    }

    private ServiceBooking booking(UUID customer, Instant startsAt) {
        CarService detailing = CarServiceTestData.detailing(partner);
        return ServiceBooking.hold(new ServiceBooking.Terms(customer, detailing, VehicleSize.SUV, "Montero", null,
                        null, startsAt, startsAt.plus(Duration.ofHours(3)), false, null, null, null),
                ai.motoria.carservice.domain.PriceBreakdown.of(new BigDecimal("48000"), BigDecimal.ZERO, null, null,
                        new BigDecimal("12")), ServiceBooking.Origin.DIRECT,
                CarServiceFixture.NOW.plus(Duration.ofMinutes(30)));
    }
}
