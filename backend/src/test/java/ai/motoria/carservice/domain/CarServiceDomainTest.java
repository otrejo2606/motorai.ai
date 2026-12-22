package ai.motoria.carservice.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-servicios-carro: sizes, prices per size, the amounts of a booking and the rules of a service. */
class CarServiceDomainTest {

    @Test
    void theSizeComesFromTheBodyTypeAsDocumented() {
        assertEquals(VehicleSize.COMPACT, VehicleSize.fromBody("HATCHBACK", null));
        assertEquals(VehicleSize.COMPACT, VehicleSize.fromBody("COUPE", 4));
        assertEquals(VehicleSize.SEDAN, VehicleSize.fromBody("SEDAN", 5));
        assertEquals(VehicleSize.SEDAN, VehicleSize.fromBody("WAGON", 5));
        assertEquals(VehicleSize.SUV, VehicleSize.fromBody("CROSSOVER", 5));
        assertEquals(VehicleSize.SUV, VehicleSize.fromBody("SUV", 5));
        assertEquals(VehicleSize.SUV, VehicleSize.fromBody("SUV", null));
        assertEquals(VehicleSize.LARGE, VehicleSize.fromBody("SUV", 7));
        assertEquals(VehicleSize.LARGE, VehicleSize.fromBody("PICKUP", 5));
        assertEquals(VehicleSize.VAN, VehicleSize.fromBody("MINIVAN", 7));
        assertNull(VehicleSize.fromBody("MOTORCYCLE", 2));
        assertNull(VehicleSize.fromBody(null, null));
    }

    @Test
    void theServiceGivesThePriceOfEachSize() {
        CarService service = CarServiceTestData.detailing(UUID.randomUUID());
        assertEquals(new BigDecimal("48000"), service.priceFor(VehicleSize.SUV).orElseThrow());
        assertEquals(new BigDecimal("55000"), service.priceFor(VehicleSize.LARGE).orElseThrow());
        assertEquals(new BigDecimal("35000"), service.fromPrice().orElseThrow());
        assertEquals(5, service.priceTable().size());
        assertTrue(service.priceFor(null).isEmpty());
    }

    @Test
    void aSizeTheServiceDoesNotOfferHasNoPrice() {
        CarService service = CarService.create(UUID.randomUUID(), CarServiceTestData.data(ServiceCategory.DETAILING,
                Map.of(VehicleSize.SEDAN, new BigDecimal("40000"))));
        assertTrue(service.priceFor(VehicleSize.VAN).isEmpty());
    }

    @Test
    void aServiceThatIsBookedNeedsAPriceAndValidAmounts() {
        UUID partner = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> CarService.create(partner,
                CarServiceTestData.data(ServiceCategory.DETAILING, Map.of())));
        assertThrows(IllegalArgumentException.class, () -> CarService.create(partner,
                CarServiceTestData.data(ServiceCategory.DETAILING, Map.of(VehicleSize.SUV, BigDecimal.ZERO))));
        assertThrows(IllegalArgumentException.class, () -> CarService.create(partner,
                CarServiceTestData.data(ServiceCategory.DETAILING, Map.of(VehicleSize.SUV,
                        new BigDecimal("50000001")))));
        // Body and paint is quoted: no price needed, and never at the customer's place.
        assertEquals(BookingMode.QUOTE, CarServiceTestData.bodyPaint(partner).getBookingMode());
    }

    @Test
    void aWrapNeedsColorsInHexAndFinishes() {
        UUID partner = UUID.randomUUID();
        CarService wrap = CarServiceTestData.wrap(partner);
        assertTrue(wrap.offersColor("#1f4e5f"));
        assertFalse(wrap.offersColor("#000000"));
        assertTrue(wrap.offersFinish(WrapFinish.MATTE));
        assertFalse(wrap.offersFinish(WrapFinish.SATIN));
        assertThrows(IllegalArgumentException.class, () -> CarService.create(partner, new CarService.Data(
                ServiceCategory.WRAP, "Wrap", null, List.of(), null, 600, Map.of(), false, null,
                List.of(new CarService.Color("azul", "Azul")), List.of(WrapFinish.GLOSS), List.of(), 1)));
        assertThrows(IllegalArgumentException.class, () -> CarService.create(partner, new CarService.Data(
                ServiceCategory.WRAP, "Wrap", null, List.of(), null, 600, Map.of(), false, null,
                List.of(new CarService.Color("#112233", "Azul")), List.of(), List.of(), 1)));
    }

    @Test
    void theCategoryOfAServiceCannotChange() {
        CarService service = CarServiceTestData.detailing(UUID.randomUUID());
        assertThrows(IllegalArgumentException.class, () -> service.update(CarServiceTestData.data(
                ServiceCategory.TINT_PPF, CarServiceTestData.prices(1000, 1000, 1000, 1000, 1000))));
    }

    @Test
    void eachPartnerKindOffersItsCategories() {
        assertTrue(ServiceCategory.allowedFor("BODY_PAINT").contains(ServiceCategory.BODY_PAINT));
        assertFalse(ServiceCategory.allowedFor("BODY_PAINT").contains(ServiceCategory.WRAP));
        assertTrue(ServiceCategory.allowedFor("WORKSHOP").contains(ServiceCategory.INSTALLATION));
        assertTrue(ServiceCategory.allowedFor("TINT_PPF").contains(ServiceCategory.TINT_PPF));
        assertTrue(ServiceCategory.allowedFor("INSPECTION_CENTER").isEmpty());
    }

    @Test
    void theDiscountIsTakenFromTheCommissionAndThePartnerReceivesTheSame() {
        PriceBreakdown plain = PriceBreakdown.of(new BigDecimal("48000"), BigDecimal.ZERO, null, null,
                new BigDecimal("12"));
        assertEquals(new BigDecimal("48000.00"), plain.total());
        assertEquals(new BigDecimal("5760.00"), plain.commission());
        assertEquals(new BigDecimal("42240.00"), plain.partnerPayout());

        PriceBreakdown seller = PriceBreakdown.of(new BigDecimal("48000"), BigDecimal.ZERO, new BigDecimal("10"),
                "SELLER", new BigDecimal("12"));
        assertEquals(new BigDecimal("4800.00"), seller.discount());
        assertEquals(new BigDecimal("43200.00"), seller.total());
        assertEquals(new BigDecimal("960.00"), seller.commission());
        assertEquals(plain.partnerPayout(), seller.partnerPayout());

        PriceBreakdown mobile = PriceBreakdown.of(new BigDecimal("26000"), new BigDecimal("8000"), null, null,
                new BigDecimal("12"));
        assertEquals(new BigDecimal("34000.00"), mobile.total());
        assertEquals(new BigDecimal("4080.00"), mobile.commission());
        assertEquals(new BigDecimal("29920.00"), mobile.partnerPayout());
    }

    @Test
    void theDiscountNeverPassesTwentyFivePercent() {
        assertThrows(IllegalArgumentException.class, () -> PriceBreakdown.of(new BigDecimal("48000"),
                BigDecimal.ZERO, new BigDecimal("26"), "PACK", new BigDecimal("30")));
    }

    @Test
    void theCommissionIsPerCategoryWithADefault() {
        ServiceSettings settings = ServiceSettings.defaults();
        assertEquals(0, new BigDecimal("12").compareTo(settings.commissionFor(ServiceCategory.WRAP)));
        settings.update(new ServiceSettings.Data(Map.of(ServiceCategory.WRAP, new BigDecimal("8")),
                new BigDecimal("12"), 24, 40, 5, new BigDecimal("10"), null, null));
        assertEquals(0, new BigDecimal("8").compareTo(settings.commissionFor(ServiceCategory.WRAP)));
        assertEquals(0, new BigDecimal("12").compareTo(settings.commissionFor(ServiceCategory.DETAILING)));
        // An informative tint text always carries its source; empty by default.
        assertNull(ServiceSettings.defaults().getTintInfoText());
        assertThrows(IllegalArgumentException.class, () -> settings.update(new ServiceSettings.Data(Map.of(),
                new BigDecimal("12"), 24, 40, 5, new BigDecimal("10"), "Texto informativo", null)));
        assertThrows(IllegalArgumentException.class, () -> settings.update(new ServiceSettings.Data(Map.of(),
                new BigDecimal("51"), 24, 40, 5, new BigDecimal("10"), null, null)));
    }

    @Test
    void aPaidBookingIsCancelledOnlyWithNotice() {
        Instant start = Instant.parse("2026-12-30T16:00:00Z");
        ServiceBooking booking = booking(start);
        booking.attachCharge(UUID.randomUUID(), start.minus(Duration.ofDays(5)));
        booking.markPaid(start.minus(Duration.ofDays(6)));
        assertThrows(IllegalArgumentException.class, () -> booking.cancelByCustomer("no puedo",
                start.minus(Duration.ofHours(10)), Duration.ofHours(24)));
        booking.cancelByCustomer("no puedo", start.minus(Duration.ofDays(2)), Duration.ofHours(24));
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertTrue(booking.isRefundRequested());
    }

    @Test
    void aBookingIsCompletedAndRatedOnce() {
        Instant start = Instant.parse("2026-12-30T16:00:00Z");
        ServiceBooking booking = booking(start);
        assertThrows(IllegalStateException.class, () -> booking.rate(5, null, start.plus(Duration.ofDays(1))));
        booking.attachCharge(UUID.randomUUID(), start);
        booking.markPaid(start.minus(Duration.ofDays(1)));
        assertThrows(IllegalStateException.class, () -> booking.markNoShow(start.minus(Duration.ofHours(1))));
        // Audit S7: not before the appointment starts.
        assertEquals("notStarted", assertThrows(IllegalArgumentException.class,
                () -> booking.complete(start.minusSeconds(1))).getMessage());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        booking.complete(start.plus(Duration.ofHours(4)));
        booking.rate(5, "Excelente", start.plus(Duration.ofDays(1)));
        assertEquals(5, booking.getRating());
        assertThrows(IllegalStateException.class, () -> booking.rate(4, null, start.plus(Duration.ofDays(2))));
    }

    @Test
    void aQuoteRequestOfBodyAndPaintNeedsThreePhotos() {
        UUID customer = UUID.randomUUID();
        Instant deadline = Instant.parse("2026-12-23T15:00:00Z");
        assertThrows(IllegalArgumentException.class, () -> QuoteRequest.open(draft(customer,
                List.of(UUID.randomUUID(), UUID.randomUUID()), null), deadline));
        QuoteRequest ok = QuoteRequest.open(draft(customer, List.of(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID()), null), deadline);
        assertTrue(ok.isOwnedBy(customer));
        assertFalse(ok.isOwnedBy(UUID.randomUUID()));
        // From an AI inspection, the photo of the damage is enough.
        QuoteRequest fromInspection = QuoteRequest.open(draft(customer, List.of(UUID.randomUUID()),
                UUID.randomUUID()), deadline);
        assertEquals(1, fromInspection.getPhotos().size());
        assertThrows(IllegalArgumentException.class, () -> QuoteRequest.open(draft(customer,
                java.util.stream.Stream.generate(UUID::randomUUID).limit(7).toList(), null), deadline));
    }

    @Test
    void aPartnerQuoteHasAReasonablePriceAndTerm() {
        PartnerQuote quote = PartnerQuote.sendTo(UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("3.2"));
        Instant now = Instant.parse("2026-12-22T15:00:00Z");
        assertThrows(IllegalArgumentException.class, () -> quote.answer(new BigDecimal("500"), 3, "6 meses", null,
                UUID.randomUUID(), now));
        assertThrows(IllegalArgumentException.class, () -> quote.answer(new BigDecimal("185000"), 0, "6 meses", null,
                UUID.randomUUID(), now));
        quote.answer(new BigDecimal("185000"), 4, "1 año", "Incluye pintura", UUID.randomUUID(), now);
        assertEquals(PartnerQuoteStatus.ANSWERED, quote.getStatus());
    }

    static QuoteRequest.Draft draft(UUID customer, List<UUID> photos, UUID findingId) {
        return new QuoteRequest.Draft(customer, ServiceCategory.BODY_PAINT, null,
                "Golpe en la puerta trasera derecha con raspón", photos, "Montero Sport 2014", VehicleSize.SUV, null,
                "101", "San José", null, null, null, null, null, findingId == null ? null : UUID.randomUUID(),
                findingId, findingId == null ? null : "DOOR:DENT:MINOR");
    }

    static ServiceBooking booking(Instant start) {
        CarService service = CarServiceTestData.detailing(UUID.randomUUID());
        return ServiceBooking.hold(new ServiceBooking.Terms(UUID.randomUUID(), service, VehicleSize.SUV,
                        "Montero Sport", null, null, start, start.plus(Duration.ofHours(3)), false, null, null, null),
                PriceBreakdown.of(new BigDecimal("48000"), BigDecimal.ZERO, null, null, new BigDecimal("12")),
                ServiceBooking.Origin.DIRECT, start.minus(Duration.ofDays(7)));
    }
}
