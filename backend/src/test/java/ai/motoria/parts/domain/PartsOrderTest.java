package ai.motoria.parts.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-marketplace-accesorios: the life of an order paid online or at the store. */
public class PartsOrderTest {

    static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");
    static final Duration CONFIRM = Duration.ofHours(24);
    static final Duration RETURN = Duration.ofDays(7);

    static PartsOrderItem.Draft tires(boolean install) {
        return new PartsOrderItem.Draft(UUID.randomUUID(), "llantas", "Michelin Primacy SUV+ 225/55 R18",
                ProductCondition.NEW, 4, new BigDecimal("98500"), install, new BigDecimal("2500"), install,
                new BigDecimal("5000"));
    }

    public static PartsOrderItem.Draft mats() {
        return new PartsOrderItem.Draft(UUID.randomUUID(), "interior", "WeatherTech alfombras", ProductCondition.NEW,
                1, new BigDecimal("45000"), false, BigDecimal.ZERO, false, BigDecimal.ZERO);
    }

    public static PartsOrder online(DeliveryOption delivery, PartsOrderItem.Draft... items) {
        return PartsOrder.place(UUID.randomUUID(), UUID.randomUUID(), new PartsOrder.Terms(PaymentMode.ONLINE, delivery,
                null, null, LocalDate.of(2026, 12, 28), new BigDecimal("3500"), null, null), List.of(items), NOW,
                CONFIRM);
    }

    @Test
    void totalsOfProductsServicesAndShipping() {
        PartsOrder installed = online(DeliveryOption.STORE_INSTALL, tires(true), mats());
        assertEquals(new BigDecimal("439000"), installed.getProductsTotal());
        assertEquals(new BigDecimal("15000"), installed.getServicesTotal());
        assertEquals(BigDecimal.ZERO, installed.getShippingTotal());
        assertEquals(new BigDecimal("454000"), installed.getTotal());
        assertEquals(OrderStatus.PENDING_PAYMENT, installed.getStatus());
        PartsOrder shipped = online(DeliveryOption.SHIPPING, mats());
        assertEquals(new BigDecimal("48500"), shipped.getTotal());
        assertThrows(IllegalArgumentException.class, () -> online(DeliveryOption.PICKUP, tires(true)),
                "installation only with installation at the store");
    }

    @Test
    void paidConfirmedDeliveredAndCompletedAfterTheReturnWindow() {
        PartsOrder order = online(DeliveryOption.PICKUP, mats());
        order.attachCharge(UUID.randomUUID());
        assertTrue(order.markPaid(NOW, CONFIRM));
        assertFalse(order.markPaid(NOW, CONFIRM), "only once");
        assertEquals(NOW.plus(CONFIRM), order.getConfirmBy());
        order.confirm("Hay existencia", NOW.plusSeconds(3600));
        order.deliver(null, NOW.plus(Duration.ofDays(1)), RETURN);
        assertTrue(order.returnable(NOW.plus(Duration.ofDays(2))));
        assertFalse(order.complete(NOW.plus(Duration.ofDays(3))), "the window is still open");
        assertTrue(order.complete(NOW.plus(Duration.ofDays(8))));
        assertEquals(OrderStatus.COMPLETED, order.getStatus());
        assertFalse(order.isRefundRequested());
    }

    @Test
    void theStoreHasADeadlineToConfirmOrTheOrderIsRefunded() {
        PartsOrder order = online(DeliveryOption.PICKUP, mats());
        order.attachCharge(UUID.randomUUID());
        order.markPaid(NOW, CONFIRM);
        assertFalse(order.timeOut(NOW.plus(Duration.ofHours(23))));
        assertTrue(order.timeOut(NOW.plus(Duration.ofHours(24))));
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals(PartsOrder.TIMEOUT_REASON, order.getReason());
        assertTrue(order.isRefundRequested());
    }

    @Test
    void anUnpaidOrderExpiresWithoutRefund() {
        PartsOrder order = online(DeliveryOption.PICKUP, mats());
        assertTrue(order.expire(NOW));
        assertEquals(OrderStatus.EXPIRED, order.getStatus());
        assertFalse(order.isRefundRequested());
        assertThrows(IllegalStateException.class, () -> order.confirm(null, NOW));
    }

    @Test
    void rejectionNeedsAReasonAndRefunds() {
        PartsOrder order = online(DeliveryOption.PICKUP, mats());
        order.attachCharge(UUID.randomUUID());
        order.markPaid(NOW, CONFIRM);
        assertThrows(IllegalArgumentException.class, () -> order.reject("no", NOW));
        order.reject("Sin existencia de esa medida", NOW);
        assertEquals(OrderStatus.REJECTED, order.getStatus());
        assertTrue(order.isRefundRequested());
    }

    @Test
    void aStoreCancellingAfterConfirmingGivesAReasonAndLeavesATrace() {
        PartsOrder order = online(DeliveryOption.PICKUP, mats());
        order.attachCharge(UUID.randomUUID());
        order.markPaid(NOW, CONFIRM);
        order.confirm(null, NOW);
        assertThrows(IllegalArgumentException.class, () -> order.cancelByStore(" ", NOW));
        assertEquals(null, order.getStoreCancelledAt());
        order.cancelByStore("Se dañó la pieza en bodega", NOW);
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals(NOW, order.getStoreCancelledAt(), "counted for the backoffice");
    }

    @Test
    void installedProductsAreNotReturnedAndAReturnStopsTheCompletion() {
        PartsOrder installed = online(DeliveryOption.STORE_INSTALL, tires(true));
        installed.attachCharge(UUID.randomUUID());
        installed.markPaid(NOW, CONFIRM);
        installed.confirm(null, NOW);
        installed.deliver(null, NOW, RETURN);
        assertFalse(installed.returnable(NOW.plusSeconds(60)), "installed products follow the warranty");

        PartsOrder order = online(DeliveryOption.PICKUP, mats());
        order.attachCharge(UUID.randomUUID());
        order.markPaid(NOW, CONFIRM);
        order.confirm(null, NOW);
        order.deliver(null, NOW, RETURN);
        order.requestReturn("No le queda al carro", NOW.plus(Duration.ofDays(2)));
        assertFalse(order.complete(NOW.plus(Duration.ofDays(9))), "an open return holds the order");
        order.resolveReturn(true, null, NOW.plus(Duration.ofDays(9)));
        assertEquals(OrderStatus.RETURNED, order.getStatus());
        assertTrue(order.isRefundRequested());
    }

    @Test
    void payingAtTheStoreStartsReservedAndNeverRefunds() {
        PartsOrder order = PartsOrder.place(UUID.randomUUID(), UUID.randomUUID(), new PartsOrder.Terms(
                PaymentMode.IN_STORE, DeliveryOption.PICKUP, null, null, LocalDate.of(2026, 12, 28), null, null, null),
                List.of(mats()), NOW, CONFIRM);
        assertEquals(OrderStatus.RESERVED, order.getStatus());
        assertEquals(NOW.plus(CONFIRM), order.getConfirmBy());
        order.cancelByBuyer(null, NOW);
        assertFalse(order.isRefundRequested());
    }
}
