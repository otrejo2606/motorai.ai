package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.BookingStatus;
import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.CarServiceTestData;
import ai.motoria.carservice.domain.PriceBreakdown;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.parts.domain.OrderStatus;
import ai.motoria.parts.domain.PartsOrder;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.service.PartsPackHarness;
import org.junit.jupiter.api.BeforeEach;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Audit S6, complete: a mixed pack (two services and the products of two stores, 10 % off, ONE charge) with the real
 * services and marketplace modules talking through their ports. Whoever the customer gives up first, a service or a
 * product order, the rest of the pack loses its discount and the difference is withheld from that refund; the refunds
 * of everything add up to exactly what was paid, none is negative and partners and stores receive the same.
 * <pre>
 *   tint      ₡130 000 → ₡117 000        mats     ₡45 000 → ₡40 500
 *   PPF       ₡480 000 → ₡432 000        snorkel  ₡189 000 → ₡170 100        paid: ₡759 600
 * </pre>
 */
class PackCancellationTest {

    private static final BigDecimal PAID = CarServiceFixture.crc(759_600);

    private final CarServiceFixture fixture = new CarServiceFixture();
    private final BookingService service = fixture.bookings;
    private final UUID purchase = UUID.randomUUID();
    private final UUID charge = UUID.randomUUID();
    private PartsPackHarness parts;
    private ServiceBooking tint;
    private ServiceBooking ppf;
    private PartsOrder mats;
    private PartsOrder snorkel;

    @BeforeEach
    void setUp() {
        ServicePackDiscountPortAdapter servicePacks = new ServicePackDiscountPortAdapter();
        servicePacks.bookings = service.bookings;
        parts = new PartsPackHarness(fixture.customer, service.chargePort, service.notifications, servicePacks);
        service.parts = parts.port;
        when(service.agenda.operatorsOf(any())).thenReturn(List.of());
        List<PartsOrder> orders = parts.placePaid(purchase, fixture.customer, charge);
        mats = orders.get(0);
        snorkel = orders.get(1);
        tint = booking("130000", 3);
        ppf = booking("480000", 4);
        when(service.bookings.ofReferenceForUpdate(purchase)).thenReturn(List.of(tint, ppf));
        assertEquals(new BigDecimal("40500"), mats.getTotal());
        assertEquals(new BigDecimal("170100"), snorkel.getTotal());
        assertEquals(0, PAID.compareTo(tint.getTotal().add(ppf.getTotal()).add(mats.getTotal())
                .add(snorkel.getTotal())));
    }

    private ServiceBooking booking(String price, int daysAhead) {
        CarService detailing = CarServiceTestData.detailing(UUID.randomUUID());
        Instant startsAt = CarServiceFixture.NOW.plus(Duration.ofDays(daysAhead));
        ServiceBooking booking = ServiceBooking.hold(new ServiceBooking.Terms(fixture.customer, detailing,
                        VehicleSize.SUV, "Montero", null, null, startsAt, startsAt.plus(Duration.ofHours(3)), false,
                        null, null, null),
                PriceBreakdown.of(new BigDecimal(price), BigDecimal.ZERO, new BigDecimal("10"), "PACK",
                        new BigDecimal("12")),
                new ServiceBooking.Origin(purchase, parts.kitId, null, true),
                CarServiceFixture.NOW.plus(Duration.ofMinutes(30)));
        booking.attachCharge(charge, CarServiceFixture.NOW);
        booking.markPaid(CarServiceFixture.NOW.minus(Duration.ofHours(1)));
        when(service.bookings.findById(booking.getId())).thenReturn(booking);
        return booking;
    }

    private static void assertMoney(long expected, BigDecimal actual, String message) {
        assertEquals(0, BigDecimal.valueOf(expected).compareTo(actual), message + ": " + actual);
    }

    /** Everything still alive in the pack, at what it costs now. */
    private BigDecimal kept() {
        BigDecimal total = BigDecimal.ZERO;
        for (ServiceBooking booking : List.of(tint, ppf)) {
            if (booking.getStatus() != BookingStatus.CANCELLED) {
                total = total.add(booking.getTotal());
            }
        }
        for (PartsOrder order : List.of(mats, snorkel)) {
            if (!order.getStatus().isFinal()) {
                total = total.add(order.getTotal());
            }
        }
        return total;
    }

    @Test
    void cancellingAServiceMakesTheServicesAndTheProductsOfThePackLoseTheirDiscount() {
        ServiceViews.Booking view = service.cancelMine(tint.getId(), "Ya no lo quiero");

        // The rest loses 48 000 (PPF) + 4 500 (mats) + 18 900 (snorkel) = 71 400, withheld from the 117 000 paid.
        assertMoney(71_400, view.packDiscountLost(), "pack discount lost");
        assertMoney(45_600, view.refundAmount(), "refund");
        verify(service.chargePort).refundPaid(eq(charge), eq(CarServiceFixture.crc(45_600)), any(String.class));
        assertMoney(480_000, ppf.getTotal(), "the PPF at its price without discount");
        assertNull(ppf.getDiscountReason());
        assertMoney(45_000, mats.getTotal(), "the mats at their price without discount");
        assertMoney(0, mats.getDiscountTotal(), "no discount left on the mats");
        assertMoney(0, mats.getItems().get(0).getDiscount(), "nor on their line");
        assertMoney(4_500, mats.getPackDiscountForfeited(), "what the order gave up");
        assertMoney(189_000, snorkel.getTotal(), "the snorkel at its price without discount");
        assertEquals(OrderStatus.PAID, snorkel.getStatus(), "the orders go on");
        assertEquals(0, PAID.compareTo(view.refundAmount().add(kept())), "nothing is lost or invented");
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(service.notifications).notify(eq(fixture.customer), eq(NotificationPort.NotificationType.CAR_SERVICE),
                eq("Reembolso de la reserva " + tint.getCode()), body.capture(), any());
        assertTrue(body.getValue().contains("₡117000") && body.getValue().contains("₡71400")
                && body.getValue().contains("₡45600") && body.getValue().contains("productos"), body.getValue());
    }

    @Test
    void cancellingEverythingAfterAServiceGivesBackExactlyWhatWasPaid() {
        BigDecimal first = service.cancelMine(tint.getId(), null).refundAmount();
        PartsViews.Order second = parts.cancelByBuyer(mats);
        BigDecimal third = service.cancelMine(ppf.getId(), null).refundAmount();
        PartsViews.Order fourth = parts.cancelByBuyer(snorkel);

        assertMoney(45_600, first, "the tint, less the discount of the rest");
        assertMoney(45_000, second.refundAmount(), "the mats at what they now cost");
        assertMoney(0, second.packDiscountLost(), "nothing left to lose");
        assertMoney(480_000, third, "the PPF at what it now costs");
        assertMoney(189_000, fourth.refundAmount(), "the snorkel at what it now costs");
        assertEquals(0, PAID.compareTo(first.add(second.refundAmount()).add(third).add(fourth.refundAmount())),
                "the four refunds add up to the one charge");
        assertMoney(0, kept(), "nothing is left");
        ArgumentCaptor<BigDecimal> refunded = ArgumentCaptor.forClass(BigDecimal.class);
        verify(service.chargePort, atLeastOnce()).refundPaid(eq(charge), refunded.capture(), any(String.class));
        assertEquals(0, PAID.compareTo(refunded.getAllValues().stream().reduce(BigDecimal.ZERO, BigDecimal::add)),
                "and that is what the payment module was asked to give back");
    }

    @Test
    void cancellingAProductOrderMakesTheOtherOrdersAndTheServicesLoseTheirDiscount() {
        PartsViews.Order view = parts.cancelByBuyer(snorkel);

        // The rest loses 4 500 (mats) + 13 000 (tint) + 48 000 (PPF) = 65 500, withheld from the 170 100 paid.
        assertEquals(OrderStatus.CANCELLED, view.status());
        assertMoney(65_500, view.packDiscountLost(), "pack discount lost");
        assertMoney(104_600, view.refundAmount(), "refund");
        assertTrue(view.refundRequested());
        verify(service.chargePort).refundPaid(eq(charge), eq(new BigDecimal("104600")), any(String.class));
        assertMoney(45_000, mats.getTotal(), "the mats at their price without discount");
        assertMoney(130_000, tint.getTotal(), "the tint at its price without discount");
        assertMoney(480_000, ppf.getTotal(), "the PPF at its price without discount");
        assertNull(tint.getDiscountReason());
        assertEquals(ppf.getCommissionGross(), ppf.getCommission(), "Motoria no longer absorbs a discount");
        assertMoney(422_400, ppf.getPartnerPayout(), "the partner receives the same");
        assertEquals(0, PAID.compareTo(view.refundAmount().add(kept())), "nothing is lost or invented");
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(service.notifications).notify(eq(fixture.customer), eq(NotificationPort.NotificationType.PARTS_ORDER),
                eq("Reembolso del pedido " + snorkel.getCode()), body.capture(), any());
        assertTrue(body.getValue().contains("₡170100") && body.getValue().contains("₡65500")
                && body.getValue().contains("₡104600") && body.getValue().contains("Usted"), body.getValue());
    }

    @Test
    void aRefundIsNeverNegativeAndWhatCannotBeWithheldStaysAsDiscountOfTheRest() {
        PartsViews.Order first = parts.cancelByBuyer(mats);

        // Paid 40 500 and the rest would lose 79 900: nothing is refunded, nothing more is owed. The snorkel loses its
        // 18 900 and the services 21 600 (the tint its 13 000, the PPF 8 600 of its 48 000).
        assertMoney(0, first.refundAmount(), "refund");
        assertMoney(40_500, first.packDiscountLost(), "withheld: all that was paid for the order");
        assertFalse(first.refundRequested());
        verify(service.chargePort, never()).refundPaid(any(), any(BigDecimal.class), any(String.class));
        assertMoney(189_000, snorkel.getTotal(), "the snorkel without discount");
        assertMoney(130_000, tint.getTotal(), "the tint without discount");
        assertMoney(39_400, ppf.getDiscount(), "what could not be withheld stays as discount");
        assertMoney(440_600, ppf.getTotal(), "the PPF with the discount that is left");
        assertEquals("PACK", ppf.getDiscountReason());
        assertEquals(0, PAID.compareTo(kept()), "all the money is still in what the customer keeps");

        // The successive cancellations, from both sides, still add up to exactly what was paid.
        PartsViews.Order second = parts.cancelByBuyer(snorkel);
        assertMoney(39_400, second.packDiscountLost(), "the PPF loses the rest of its discount");
        assertMoney(149_600, second.refundAmount(), "189 000 − 39 400");
        assertMoney(480_000, ppf.getTotal(), "the PPF without discount");
        BigDecimal third = service.cancelMine(tint.getId(), null).refundAmount();
        BigDecimal fourth = service.cancelMine(ppf.getId(), null).refundAmount();
        assertMoney(130_000, third, "the tint at what it now costs");
        assertMoney(480_000, fourth, "the PPF at what it now costs");
        assertEquals(0, PAID.compareTo(first.refundAmount().add(second.refundAmount()).add(third).add(fourth)),
                "the four refunds add up to the one charge");
        for (BigDecimal refund : List.of(first.refundAmount(), second.refundAmount(), third, fourth)) {
            assertTrue(refund.signum() >= 0, "never negative");
        }
    }

    @Test
    void anOrderTheStoreRejectsIsRefundedWholeAndTheRestKeepsItsDiscount() {
        PartsViews.Order view = parts.storeAction(mats, "reject", "Sin existencia", null);

        assertEquals(OrderStatus.REJECTED, view.status());
        assertMoney(40_500, view.refundAmount(), "it was not the customer's decision");
        assertMoney(0, view.packDiscountLost(), "nothing withheld");
        verify(service.chargePort).refundPaid(eq(charge), eq(new BigDecimal("40500")), any(String.class));
        assertMoney(170_100, snorkel.getTotal(), "the snorkel keeps its discount");
        assertMoney(432_000, ppf.getTotal(), "and so do the services");

        // The customer then gives a service up: the discount of what is left is withheld as always.
        ServiceViews.Booking cancelled = service.cancelMine(tint.getId(), null);
        assertMoney(66_900, cancelled.packDiscountLost(), "48 000 + 18 900; the rejected order has nothing to lose");
        assertMoney(50_100, cancelled.refundAmount(), "117 000 − 66 900");
        assertEquals(0, PAID.compareTo(view.refundAmount().add(cancelled.refundAmount()).add(kept())));
    }

    @Test
    void anAcceptedReturnIsTheCustomersDecisionToo() {
        parts.storeAction(snorkel, "confirm", null, null);
        parts.storeAction(snorkel, "deliver", null, null);
        parts.orders.requestReturn(snorkel.getId(), "No calza en mi carro");

        PartsViews.Order view = parts.storeAction(snorkel, "return", null, true);

        assertEquals(OrderStatus.RETURNED, view.status());
        assertMoney(65_500, view.packDiscountLost(), "pack discount lost");
        assertMoney(104_600, view.refundAmount(), "refund");
        assertMoney(480_000, ppf.getTotal(), "the PPF at its price without discount");
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(service.notifications).notify(eq(fixture.customer), eq(NotificationPort.NotificationType.PARTS_ORDER),
                eq("Devolución del pedido " + snorkel.getCode() + " aceptada"), body.capture(), any());
        assertTrue(body.getValue().contains("₡104600"), body.getValue());
    }

    @Test
    void theStoresAndThePartnersReceiveTheSameAfterTheDiscountIsLost() {
        BigDecimal payout = ppf.getPartnerPayout();
        service.cancelMine(tint.getId(), null);

        parts.complete(snorkel);

        // Sale 189 000 (the customer paid the discount back through the smaller refund) − fee 10 % = 170 100: the
        // same as with the pack (170 100 − a fee already given away) and as without it.
        assertMoney(170_100, parts.storeNet(parts.snorkelStore.getId()), "what the store is owed");
        assertEquals(payout, ppf.getPartnerPayout(), "what the partner is owed");

        // A later refund by the backoffice gives back what the order now costs and leaves the store at zero.
        parts.orders.adminAction(snorkel.getId(), "refund", "Reclamo por garantía", null);
        assertMoney(0, parts.storeNet(parts.snorkelStore.getId()), "refund and reversal leave the store at zero");
        verify(service.chargePort).refundPaid(eq(charge), eq(new BigDecimal("189000")), any(String.class));
    }

    @Test
    void anOrderCompletedBeforeTheDiscountIsLostLeavesTheStoreAtZeroWhenRefunded() {
        parts.complete(snorkel);
        assertMoney(170_100, parts.storeNet(parts.snorkelStore.getId()), "sale 170 100 and no fee left to pay");

        service.cancelMine(tint.getId(), null);

        assertMoney(189_000, snorkel.getTotal(), "a completed order loses the discount too");
        assertMoney(170_100, parts.storeNet(parts.snorkelStore.getId()), "its account does not move");
        parts.orders.adminAction(snorkel.getId(), "refund", "Reclamo por garantía", null);
        assertMoney(0, parts.storeNet(parts.snorkelStore.getId()), "the refund reverses the sale that was booked");
        verify(service.chargePort).refundPaid(eq(charge), eq(new BigDecimal("189000")), any(String.class));
    }
}
