package ai.motoria.parts.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.parts.domain.DeliveryOption;
import ai.motoria.parts.domain.LedgerKind;
import ai.motoria.parts.domain.OrderStatus;
import ai.motoria.parts.domain.PartCategory;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsOrder;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.PartsTestData;
import ai.motoria.parts.domain.PaymentMode;
import ai.motoria.parts.domain.StoreKind;
import ai.motoria.parts.domain.StoreLedgerEntry;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.repository.PartBrandRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsOrderRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.StoreLedgerRepository;
import ai.motoria.parts.repository.StoreOperatorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-marketplace-accesorios: checkout of one store paid online, store deadline, refunds and the store's account. */
class OrderServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");
    private final OrderService service = new OrderService();
    private final UUID buyer = UUID.randomUUID();
    private PartsStore store;
    private PartOffer tires;
    private PartOffer mats;
    private final List<StoreLedgerEntry> booked = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service.orders = mock(PartsOrderRepository.class);
        service.offers = mock(PartOfferRepository.class);
        service.stores = mock(PartsStoreRepository.class);
        service.brands = mock(PartBrandRepository.class);
        service.operators = mock(StoreOperatorRepository.class);
        service.ledger = mock(StoreLedgerRepository.class);
        service.categoryService = mock(CategoryService.class);
        service.partners = mock(PartnerSchedulingPort.class);
        service.garage = mock(GarageVehiclesPort.class);
        service.chargePort = mock(ChargePort.class);
        service.notifications = mock(NotificationPort.class);
        service.userContacts = mock(UserContactPort.class);
        service.currentUser = mock(CurrentUser.class);
        service.settings = PartsSettings.of(new BigDecimal("10"), PartsSettings.CommissionBase.PRODUCTS,
                BigDecimal.valueOf(30_000));
        service.clock = () -> NOW;
        when(service.currentUser.id()).thenReturn(buyer);
        store = PartsStore.apply(UUID.randomUUID(), new PartsStore.Profile("Llantera aliada ficticia", "Ficticia SA",
                "3101000001", StoreKind.TIRES, "SAN_JOSE", "Escazú", "Calle 1", "2222-0000", "t@example.cr", null));
        store.approve(null, "bo", NOW);
        tires = PartsTestData.offer(store.getId(), UUID.randomUUID(), 98_500, true);
        mats = PartsTestData.item(store.getId(), "interior", 45_000, true, List.of());
        when(service.stores.findById(store.getId())).thenReturn(store);
        when(service.offers.findById(tires.getId())).thenReturn(tires);
        when(service.offers.findById(mats.getId())).thenReturn(mats);
        when(service.categoryService.directory()).thenReturn(new CategoryDirectory(List.of(
                category("llantas", new BigDecimal("6"), true), category("interior", new BigDecimal("10"), false))));
        when(service.chargePort.available()).thenReturn(true);
        when(service.chargePort.open(any())).thenAnswer(call -> new ChargeSnapshot(UUID.randomUUID(),
                ChargePurpose.PARTS_ORDER, ((ChargeRequest) call.getArgument(0)).referenceId(), "PENDING",
                ((ChargeRequest) call.getArgument(0)).amount(), "CRC", "https://pay.example/checkout", NOW));
        when(service.chargePort.find(any())).thenReturn(Optional.empty());
        when(service.ledger.findEntry(any(), any())).thenAnswer(call -> booked.stream()
                .filter(entry -> entry.getOrderId().equals(call.getArgument(0))
                        && entry.getKind() == call.getArgument(1)).findFirst());
        org.mockito.Mockito.doAnswer(call -> booked.add(call.getArgument(0))).when(service.ledger).persist(
                any(StoreLedgerEntry.class));
    }

    private static PartCategory category(String code, BigDecimal pct, boolean installable) {
        return PartCategory.create(code, new PartCategory.Data(null, code, code, "tire", 10, true, installable,
                code.equals("llantas"), List.of("NEW", "REFURBISHED"), pct, List.of(), null));
    }

    private PartsRequests.PlaceOrder cart(DeliveryOption delivery, PaymentMode mode, PartsRequests.CartItem... items) {
        return new PartsRequests.PlaceOrder(List.of(items), delivery, mode, null, LocalDate.of(2026, 12, 28), null,
                null);
    }

    @Test
    void checkoutOfOneStoreHoldsTheStockAndOpensTheCharge() {
        PartsViews.Order order = service.place(cart(DeliveryOption.STORE_INSTALL, null,
                new PartsRequests.CartItem(tires.getId(), 4, true, true),
                new PartsRequests.CartItem(mats.getId(), 1, false, false)));
        assertEquals(OrderStatus.PENDING_PAYMENT, order.status());
        assertEquals(new BigDecimal("454000"), order.total());
        assertEquals("https://pay.example/checkout", order.checkoutUrl());
        assertEquals(16, tires.getStock());
        ArgumentCaptor<ChargeRequest> charge = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(service.chargePort).open(charge.capture());
        assertEquals(ChargePurpose.PARTS_ORDER, charge.getValue().purpose());
        assertEquals(buyer, charge.getValue().payerId());
        verify(service.notifications, never()).notify(any(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void oneOrderPerStoreAndOnlyWhatTheStoreAccepts() {
        PartOffer other = PartsTestData.item(UUID.randomUUID(), "interior", 10_000, true, List.of());
        when(service.offers.findById(other.getId())).thenReturn(other);
        assertThrows(BusinessRuleException.class, () -> service.place(cart(DeliveryOption.PICKUP, null,
                new PartsRequests.CartItem(mats.getId(), 1, false, false),
                new PartsRequests.CartItem(other.getId(), 1, false, false))));
        assertThrows(BusinessRuleException.class, () -> service.place(cart(DeliveryOption.PICKUP,
                PaymentMode.IN_STORE, new PartsRequests.CartItem(mats.getId(), 1, false, false))),
                "paying at the store is off by default");
        assertThrows(InvalidStateException.class, () -> service.place(cart(DeliveryOption.PICKUP, null,
                new PartsRequests.CartItem(mats.getId(), 11, false, false))), "not enough stock");
        when(service.chargePort.available()).thenReturn(false);
        assertThrows(InvalidStateException.class, () -> service.place(cart(DeliveryOption.PICKUP, null,
                new PartsRequests.CartItem(mats.getId(), 1, false, false))), "no payment provider");
    }

    @Test
    void ordersToPayAtTheStoreAreLimitedPerBuyerAndHeldTwelveHours() {
        store.allowPayInStore(true);
        when(service.orders.openInStore(buyer, store.getId())).thenReturn(1L);
        BusinessRuleException perStore = assertThrows(BusinessRuleException.class, () -> service.place(cart(
                DeliveryOption.PICKUP, PaymentMode.IN_STORE, new PartsRequests.CartItem(mats.getId(), 1, false, false))));
        assertEquals(ai.motoria.parts.exception.PartsErrorCodes.PARTS_IN_STORE_LIMIT, perStore.getCode());

        when(service.orders.openInStore(buyer, store.getId())).thenReturn(0L);
        when(service.orders.openInStore(buyer, null)).thenReturn(3L);
        assertThrows(BusinessRuleException.class, () -> service.place(cart(DeliveryOption.PICKUP, PaymentMode.IN_STORE,
                new PartsRequests.CartItem(mats.getId(), 1, false, false))), "three open in all stores");
        assertEquals(10, mats.getStock(), "nothing was held");

        when(service.orders.openInStore(buyer, null)).thenReturn(2L);
        service.place(cart(DeliveryOption.PICKUP, PaymentMode.IN_STORE,
                new PartsRequests.CartItem(mats.getId(), 1, false, false)));
        ArgumentCaptor<PartsOrder> saved = ArgumentCaptor.forClass(PartsOrder.class);
        verify(service.orders).persist(saved.capture());
        assertEquals(OrderStatus.RESERVED, saved.getValue().getStatus());
        assertEquals(NOW.plus(Duration.ofHours(12)), saved.getValue().getConfirmBy());
        verify(service.chargePort, never()).open(any());
        verify(service.orders, org.mockito.Mockito.atLeastOnce()).lockBuyer(buyer);
    }

    private PartsOrder paidOrder() {
        PartsViews.Order view = service.place(cart(DeliveryOption.PICKUP, null,
                new PartsRequests.CartItem(mats.getId(), 2, false, false)));
        ArgumentCaptor<PartsOrder> saved = ArgumentCaptor.forClass(PartsOrder.class);
        verify(service.orders).persist(saved.capture());
        PartsOrder order = saved.getValue();
        when(service.orders.findForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(service.orders.findById(order.getId())).thenReturn(order);
        assertTrue(service.paid(view.id(), order.getChargeId()));
        return order;
    }

    @Test
    void paidOrdersReachTheStoreAndAreRefundedWhenRejected() {
        PartsOrder order = paidOrder();
        assertEquals(OrderStatus.PAID, order.getStatus());
        assertFalse(service.paid(order.getId(), UUID.randomUUID()), "another charge never pays the order");
        UUID operator = UUID.randomUUID();
        when(service.operators.userIds(store.getId())).thenReturn(List.of(operator));
        StoreService storeService = mock(StoreService.class);
        when(storeService.myActiveStore()).thenReturn(store);
        service.storeService = storeService;
        service.storeAction(order.getId(), "reject", "Sin existencia en bodega", null);
        assertEquals(OrderStatus.REJECTED, order.getStatus());
        assertEquals(10, mats.getStock(), "the stock comes back");
        verify(service.chargePort).refundPaid(eq(order.getChargeId()), anyString());
    }

    /** Audit #4: a refund the payment module refuses does not undo the rejection; other failures are not swallowed. */
    @Test
    void aRefundTheChargeRefusesDoesNotUndoTheRejection() {
        PartsOrder order = paidOrder();
        when(service.operators.userIds(store.getId())).thenReturn(List.of(UUID.randomUUID()));
        StoreService storeService = mock(StoreService.class);
        when(storeService.myActiveStore()).thenReturn(store);
        service.storeService = storeService;
        when(service.chargePort.refundPaid(eq(order.getChargeId()), anyString())).thenThrow(
                new InvalidStateException("PAYMENT_CHARGE_INVALID_STATE", "refused"));

        service.storeAction(order.getId(), "reject", "Sin existencia en bodega", null);

        assertEquals(OrderStatus.REJECTED, order.getStatus());
        assertTrue(order.isRefundRequested());
    }

    @Test
    void aFailureThatIsNotARefusalOfTheRefundFailsTheRejection() {
        PartsOrder order = paidOrder();
        when(service.operators.userIds(store.getId())).thenReturn(List.of(UUID.randomUUID()));
        StoreService storeService = mock(StoreService.class);
        when(storeService.myActiveStore()).thenReturn(store);
        service.storeService = storeService;
        when(service.chargePort.refundPaid(eq(order.getChargeId()), anyString())).thenThrow(
                new jakarta.persistence.PersistenceException("connection lost"));

        assertThrows(jakarta.persistence.PersistenceException.class,
                () -> service.storeAction(order.getId(), "reject", "Sin existencia en bodega", null));
    }

    @Test
    void aStoreThatCancelsAConfirmedOrderIsChargedTheCommissionOnce() {
        PartsOrder order = paidOrder();
        StoreService storeService = mock(StoreService.class);
        when(storeService.myActiveStore()).thenReturn(store);
        service.storeService = storeService;
        service.storeAction(order.getId(), "confirm", null, null);

        service.storeAction(order.getId(), "cancel", "El cliente no llegó", null);

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        verify(service.chargePort).refundPaid(eq(order.getChargeId()), anyString());
        List<StoreLedgerEntry> commissions = booked.stream()
                .filter(entry -> entry.getKind() == LedgerKind.COMMISSION).toList();
        assertEquals(1, commissions.size());
        assertEquals(store.getId(), commissions.get(0).getStoreId());
        assertEquals(new BigDecimal("-9000.00"), commissions.get(0).getAmount(), "10 % of interior");
        assertTrue(booked.stream().noneMatch(entry -> entry.getKind() == LedgerKind.SALE),
                "nothing was sold: only the fee");

        // Idempotent: booking again (a retried job or request) does not add a second fee.
        service.bookCommission(order, store, service.categoryService.directory(), NOW);
        assertEquals(1, booked.stream().filter(entry -> entry.getKind() == LedgerKind.COMMISSION).count());
    }

    @Test
    void aStoreThatRejectsBeforeConfirmingPaysNoCommission() {
        PartsOrder order = paidOrder();
        StoreService storeService = mock(StoreService.class);
        when(storeService.myActiveStore()).thenReturn(store);
        service.storeService = storeService;

        service.storeAction(order.getId(), "reject", "Sin existencia", null);

        assertTrue(booked.isEmpty());
    }

    @Test
    void anUnconfirmedOrderIsCancelledAndRefundedAfterTheDeadline() {
        PartsOrder order = paidOrder();
        when(service.orders.unconfirmedBefore(any())).thenReturn(List.of(order));
        service.clock = () -> NOW.plus(Duration.ofHours(25));
        assertEquals(1, service.timeOutUnconfirmed());
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        verify(service.chargePort).refundPaid(eq(order.getChargeId()), anyString());
    }

    @Test
    void anOrderCompletesAfterTheReturnWindowWithItsCommissionPerCategory() {
        PartsOrder order = paidOrder();
        order.confirm(null, NOW);
        order.deliver(null, NOW, Duration.ofDays(7));
        when(service.orders.returnWindowClosed(any())).thenReturn(List.of(order));
        service.clock = () -> NOW.plus(Duration.ofDays(7));
        assertEquals(1, service.completeDelivered());
        assertEquals(OrderStatus.COMPLETED, order.getStatus());
        StoreLedgerEntry sale = booked.stream().filter(entry -> entry.getKind() == LedgerKind.SALE).findFirst()
                .orElseThrow();
        StoreLedgerEntry commission = booked.stream().filter(entry -> entry.getKind() == LedgerKind.COMMISSION)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("90000.00"), sale.getAmount());
        assertEquals(new BigDecimal("-9000.00"), commission.getAmount(), "10 % of interior");

        service.adminAction(order.getId(), "refund", "Reclamo por garantía", null);
        assertEquals(OrderStatus.REFUNDED, order.getStatus());
        assertTrue(booked.stream().anyMatch(entry -> entry.getKind() == LedgerKind.REFUND));
        assertTrue(booked.stream().anyMatch(entry -> entry.getKind() == LedgerKind.COMMISSION_REVERSAL));
    }

    @Test
    void anExpiredChargeGivesTheStockBack() {
        PartsViews.Order view = service.place(cart(DeliveryOption.PICKUP, null,
                new PartsRequests.CartItem(mats.getId(), 3, false, false)));
        ArgumentCaptor<PartsOrder> saved = ArgumentCaptor.forClass(PartsOrder.class);
        verify(service.orders).persist(saved.capture());
        when(service.orders.findForUpdate(view.id())).thenReturn(Optional.of(saved.getValue()));
        assertEquals(7, mats.getStock());
        service.unpaid(view.id(), saved.getValue().getChargeId());
        assertEquals(OrderStatus.EXPIRED, saved.getValue().getStatus());
        assertEquals(10, mats.getStock());
    }

    /**
     * The stock is decided on the row read again under a lock: a second cart that waited for the first one sees what
     * is really left instead of overselling or failing at commit with a version conflict.
     */
    @Test
    void theStockIsTakenOnTheLockedRow() {
        org.mockito.Mockito.doAnswer(call -> {
            // Another order took 8 of the 10 mats while this request waited for the lock.
            PartOffer locked = call.getArgument(0);
            locked.takeStock(8);
            return null;
        }).when(service.offers).lockForStock(mats);

        InvalidStateException error = assertThrows(InvalidStateException.class, () -> service.place(cart(
                DeliveryOption.PICKUP, null, new PartsRequests.CartItem(mats.getId(), 3, false, false))));

        assertEquals(PartsErrorCodes.PARTS_OUT_OF_STOCK, error.getCode());
        verify(service.orders, never()).persist(any(PartsOrder.class));
    }

    @Test
    void givingTheStockBackLocksTheRowToo() {
        PartsViews.Order view = service.place(cart(DeliveryOption.PICKUP, null,
                new PartsRequests.CartItem(mats.getId(), 3, false, false)));
        ArgumentCaptor<PartsOrder> saved = ArgumentCaptor.forClass(PartsOrder.class);
        verify(service.orders).persist(saved.capture());
        when(service.orders.findForUpdate(view.id())).thenReturn(Optional.of(saved.getValue()));

        service.unpaid(view.id(), saved.getValue().getChargeId());

        verify(service.offers, org.mockito.Mockito.times(2)).lockForStock(mats);
    }
}
