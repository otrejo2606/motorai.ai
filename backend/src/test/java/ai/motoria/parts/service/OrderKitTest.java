package ai.motoria.parts.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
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
import ai.motoria.parts.domain.PartsKit;
import ai.motoria.parts.domain.SettlementPeriod;
import ai.motoria.parts.domain.StoreSettlement;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.common.exception.NotFoundException;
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
import ai.motoria.parts.repository.PartsKitRepository;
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

/**
 * add-accesorios-compatibles: «Armar mi kit». The kit discount goes on the lines of the kit, the buyer pays less and
 * Motoria books its commission net of the discount, so the store receives the same as without the kit (design D5).
 */
class OrderKitTest {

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
        service.kits = mock(PartsKitRepository.class);
        service.categoryService = mock(CategoryService.class);
        service.partners = mock(PartnerSchedulingPort.class);
        service.garage = mock(GarageVehiclesPort.class);
        service.chargePort = mock(ChargePort.class);
        service.notifications = mock(NotificationPort.class);
        service.userContacts = mock(UserContactPort.class);
        service.currentUser = mock(CurrentUser.class);
        service.servicePacks = mock(ai.motoria.common.port.ServicePackDiscountPort.class);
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
        kit();
    }

    private static PartCategory category(String code, BigDecimal pct, boolean installable) {
        return PartCategory.create(code, new PartCategory.Data(null, code, code, "tire", 10, true, installable,
                code.equals("llantas"), List.of("NEW", "REFURBISHED"), pct, List.of(), null));
    }

    private PartsRequests.PlaceOrder cart(DeliveryOption delivery, PaymentMode mode, PartsRequests.CartItem... items) {
        return new PartsRequests.PlaceOrder(List.of(items), delivery, mode, null, LocalDate.of(2026, 12, 28), null,
                null);
    }

    private PartOffer elsewhere;
    private PartsKit kit;

    private void kit() {
        other = PartsStore.apply(UUID.randomUUID(), new PartsStore.Profile("Tienda 4x4 de ejemplo",
                "Ejemplo SA", "3101000009", StoreKind.ACCESSORIES, "ALAJUELA", "Alajuela", "Calle 9", "2222-0009",
                "o@example.cr", null));
        other.approve(null, "bo", NOW);
        elsewhere = PartsTestData.item(other.getId(), "interior", 189_000, true, List.of());
        when(service.offers.findById(elsewhere.getId())).thenReturn(elsewhere);
        when(service.stores.findById(other.getId())).thenReturn(other);
        kit = PartsKit.create(new PartsKit.Data("Kit Aventura 4x4", null, new BigDecimal("10"), true, null,
                List.of(), null, null, null, null, List.of(new PartsKit.Item(tires.getId(), 4),
                new PartsKit.Item(mats.getId(), 1), new PartsKit.Item(elsewhere.getId(), 1)), 10));
        when(service.kits.findById(kit.getId())).thenReturn(kit);
    }

    private PartsRequests.CartItem line(PartOffer offer, int quantity) {
        return new PartsRequests.CartItem(offer.getId(), quantity, false, false, kit.getId());
    }

    private PartsStore other;

    /** The orders saved by the last checkout, wired to the mocked repository. */
    private List<PartsOrder> placed() {
        ArgumentCaptor<PartsOrder> saved = ArgumentCaptor.forClass(PartsOrder.class);
        verify(service.orders, org.mockito.Mockito.atLeastOnce()).persist(saved.capture());
        List<PartsOrder> all = saved.getAllValues();
        for (PartsOrder order : all) {
            when(service.orders.findForUpdate(order.getId())).thenReturn(Optional.of(order));
            when(service.orders.findById(order.getId())).thenReturn(order);
            if (order.getPurchaseId() != null) {
                when(service.orders.ofPurchaseForUpdate(order.getPurchaseId())).thenReturn(all);
            }
        }
        return all;
    }

    /** The whole kit: tires and mats of the tire store, the snorkel of the 4x4 store, in one checkout. */
    private PartsViews.Purchase wholeKit(int tireUnits) {
        return service.placePurchase(new PartsRequests.PlacePurchase(List.of(
                cart(DeliveryOption.PICKUP, null, line(tires, tireUnits), line(mats, 1)),
                cart(DeliveryOption.PICKUP, null, line(elsewhere, 1)))));
    }

    private void complete(PartsOrder order) {
        order.confirm(null, NOW);
        order.deliver(null, NOW, Duration.ofDays(7));
    }

    private BigDecimal net(UUID storeId) {
        return booked.stream().filter(entry -> entry.getStoreId().equals(storeId)).map(StoreLedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void theWholeKitInOneCheckoutGetsTheDiscountWithOneCharge() {
        PartsViews.Purchase purchase = wholeKit(4);
        PartsViews.Order tireOrder = purchase.orders().get(0);
        assertEquals(new BigDecimal("439000"), tireOrder.productsTotal());
        assertEquals(new BigDecimal("43900"), tireOrder.discountTotal(), "10 % of 394 000 + 45 000");
        assertEquals(new BigDecimal("395100"), tireOrder.total());
        assertEquals(new BigDecimal("39400"), tireOrder.items().get(0).discount());
        assertEquals(kit.getId(), tireOrder.items().get(0).kitId());
        assertEquals(new BigDecimal("18900"), purchase.orders().get(1).discountTotal());
        assertEquals(new BigDecimal("565200"), purchase.total(), "395 100 + 170 100");
        assertEquals(new BigDecimal("62800"), purchase.discountTotal());

        ArgumentCaptor<ChargeRequest> charge = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(service.chargePort).open(charge.capture());
        assertEquals(new BigDecimal("565200"), charge.getValue().amount(), "ONE charge pays every store");
        assertEquals(purchase.id(), charge.getValue().referenceId());
        List<PartsOrder> orders = placed();
        assertEquals(orders.get(0).getChargeId(), orders.get(1).getChargeId());
        assertEquals(purchase.id(), orders.get(1).getPurchaseId());
    }

    @Test
    void buyingOnlyOneStoreOfTheKitIsFullPrice() {
        PartsViews.Order view = service.place(cart(DeliveryOption.PICKUP, null, line(tires, 4), line(mats, 1)));
        assertEquals(0, view.discountTotal().signum(), "the snorkel of the other store is not in this checkout");
        assertEquals(new BigDecimal("439000"), view.total());
        assertEquals(null, view.items().get(0).kitId(), "the lines lose the kit mark");
        ArgumentCaptor<ChargeRequest> charge = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(service.chargePort).open(charge.capture());
        assertEquals(view.id(), charge.getValue().referenceId(), "a single order keeps its own charge");
    }

    @Test
    void fewerUnitsThanTheKitIsFullPriceInEveryStore() {
        PartsViews.Purchase purchase = wholeKit(2);
        assertEquals(0, purchase.discountTotal().signum());
        assertEquals(new BigDecimal("431000"), purchase.total(), "197 000 + 45 000 + 189 000 at list price");
    }

    @Test
    void extraUnitsArePaidAtFullPrice() {
        PartsViews.Purchase purchase = wholeKit(5);
        assertEquals(new BigDecimal("43900"), purchase.orders().get(0).discountTotal(), "only the four tires of the kit");
    }

    @Test
    void anItemOfTheKitOutOfStockRefusesTheKit() {
        assertTrue(elsewhere.takeStock(elsewhere.getStock()), "the snorkel sells out");
        BusinessRuleException unavailable = assertThrows(BusinessRuleException.class, () -> wholeKit(4));
        assertEquals(PartsErrorCodes.PARTS_KIT_UNAVAILABLE, unavailable.getCode());
        assertEquals(20, tires.getStock(), "nothing was held");
        verify(service.chargePort, never()).open(any());
    }

    @Test
    void aKitWithStrangersPausedItemsOrGoneIsRefused() {
        PartOffer stranger = PartsTestData.item(store.getId(), "interior", 10_000, true, List.of());
        when(service.offers.findById(stranger.getId())).thenReturn(stranger);
        BusinessRuleException invalid = assertThrows(BusinessRuleException.class, () -> service.place(cart(
                DeliveryOption.PICKUP, null, line(tires, 4), line(mats, 1), line(stranger, 1))));
        assertEquals(PartsErrorCodes.PARTS_KIT_INVALID, invalid.getCode(), "a product that is not in the kit");
        elsewhere.pause();
        BusinessRuleException paused = assertThrows(BusinessRuleException.class,
                () -> service.place(cart(DeliveryOption.PICKUP, null, line(tires, 4), line(mats, 1))));
        assertEquals(PartsErrorCodes.PARTS_KIT_UNAVAILABLE, paused.getCode());
        elsewhere.activate();
        when(service.kits.findById(kit.getId())).thenReturn(null);
        assertThrows(NotFoundException.class, () -> wholeKit(4));
        assertEquals(20, tires.getStock(), "nothing was held");
    }

    @Test
    void aPurchaseIsPaidOnline() {
        assertThrows(ai.motoria.common.exception.InvalidRequestException.class, () -> service.placePurchase(
                new PartsRequests.PlacePurchase(List.of(cart(DeliveryOption.PICKUP, PaymentMode.IN_STORE,
                        line(tires, 4), line(mats, 1)), cart(DeliveryOption.PICKUP, null, line(elsewhere, 1))))));
    }

    @Test
    void cancellingOneOrderBeforePayingCancelsThePurchaseAndBlocksThePayment() {
        PartsViews.Purchase purchase = wholeKit(4);
        List<PartsOrder> orders = placed();
        service.cancelMine(orders.get(1).getId(), "Cambié de idea");
        assertEquals(OrderStatus.CANCELLED, orders.get(0).getStatus(), "the other store loses its kit order too");
        assertEquals(OrderStatus.CANCELLED, orders.get(1).getStatus());
        verify(service.chargePort).closePending(orders.get(0).getChargeId());
        assertEquals(20, tires.getStock(), "stock back");
        assertFalse(service.paid(purchase.id(), orders.get(0).getChargeId()), "a late payment is refunded whole");
    }

    @Test
    void aPaymentThatFindsAClosedOrderPaysNoneOfThem() {
        PartsViews.Purchase purchase = wholeKit(4);
        List<PartsOrder> orders = placed();
        orders.get(1).expire(NOW);
        assertFalse(service.paid(purchase.id(), orders.get(0).getChargeId()));
        assertEquals(OrderStatus.EXPIRED, orders.get(0).getStatus(), "nothing keeps the discount alone");
    }

    @Test
    void motoriaGivesTheDiscountFromItsCommissionInEveryStoreAndRefundsReverseIt() {
        PartsViews.Purchase purchase = wholeKit(4);
        List<PartsOrder> orders = placed();
        assertTrue(service.paid(purchase.id(), orders.get(0).getChargeId()));
        assertEquals(OrderStatus.PAID, orders.get(1).getStatus(), "one payment, every order paid");
        orders.forEach(this::complete);
        when(service.orders.returnWindowClosed(any())).thenReturn(orders);
        service.clock = () -> NOW.plus(Duration.ofDays(7));
        assertEquals(2, service.completeDelivered());

        StoreLedgerEntry sale = booked.stream().filter(entry -> entry.getKind() == LedgerKind.SALE
                && entry.getStoreId().equals(store.getId())).findFirst().orElseThrow();
        StoreLedgerEntry commission = booked.stream().filter(entry -> entry.getKind() == LedgerKind.COMMISSION
                && entry.getStoreId().equals(store.getId())).findFirst().orElseThrow();
        assertEquals(new BigDecimal("395100.00"), sale.getAmount(), "what Motoria collected for this store");
        // Fee 6 % of 394 000 + 10 % of 45 000 = 28 140, minus the 43 900 of the kit: Motoria owes the store 15 760.
        assertEquals(new BigDecimal("15760.00"), commission.getAmount());
        assertEquals(new BigDecimal("410860.00"), net(store.getId()), "439 000 − 28 140: the same as without the kit");
        // Snorkel: 189 000 − fee 18 900 (10 %); the kit discount is 18 900 too, so the commission line is zero.
        assertEquals(new BigDecimal("170100.00"), net(other.getId()), "189 000 − 18 900: the same as without the kit");
        BigDecimal collected = booked.stream().filter(entry -> entry.getKind() == LedgerKind.SALE)
                .map(StoreLedgerEntry::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, collected.compareTo(purchase.total()), "the sales add up to the one charge");

        StoreSettlement settlement = StoreSettlement.issue(store.getId(), SettlementPeriod.parse("2026-12-2"),
                booked.stream().filter(entry -> entry.getStoreId().equals(store.getId())).toList(), NOW);
        assertEquals(new BigDecimal("410860.00"), settlement.getNetAmount());
        assertEquals(new BigDecimal("-15760.00"), settlement.getCommissionTotal(), "net commission of the period");

        service.adminAction(orders.get(0).getId(), "refund", "Reclamo por garantía", null);
        assertEquals(0, net(store.getId()).signum(), "refund and reversal leave the store at zero");
        assertEquals(new BigDecimal("170100.00"), net(other.getId()), "the other store is untouched");
        verify(service.chargePort).refundPaid(eq(orders.get(0).getChargeId()), eq(new BigDecimal("395100")),
                anyString());
    }

    @Test
    void aCancelledConfirmedKitOrderPaysTheFullFeeAsPenalty() {
        PartsViews.Purchase purchase = wholeKit(4);
        List<PartsOrder> orders = placed();
        assertTrue(service.paid(purchase.id(), orders.get(0).getChargeId()));
        StoreService storeService = mock(StoreService.class);
        when(storeService.myActiveStore()).thenReturn(store);
        service.storeService = storeService;
        service.storeAction(orders.get(0).getId(), "confirm", null, null);
        service.storeAction(orders.get(0).getId(), "cancel", "Sin existencia", null);
        StoreLedgerEntry commission = booked.stream().filter(entry -> entry.getKind() == LedgerKind.COMMISSION)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("-28140.00"), commission.getAmount(), "no sale, no discount to give");
        verify(service.chargePort).refundPaid(eq(orders.get(0).getChargeId()), eq(new BigDecimal("395100")),
                anyString());
    }

    // ---------- audit S6: the buyer gives up one order of a kit of several stores ----------

    @Test
    void cancellingAPaidOrderOfAKitWithholdsTheDiscountTheOtherStoresOrderLoses() {
        PartsViews.Purchase purchase = wholeKit(4);
        List<PartsOrder> orders = placed();
        assertTrue(service.paid(purchase.id(), orders.get(0).getChargeId()));

        PartsViews.Order cancelled = service.cancelMine(orders.get(1).getId(), "Cambié de idea");

        // The snorkel cost 170 100; the tire store's order loses its 43 900 of kit discount.
        assertEquals(new BigDecimal("43900"), cancelled.packDiscountLost());
        assertEquals(new BigDecimal("126200"), cancelled.refundAmount());
        verify(service.chargePort).refundPaid(eq(orders.get(0).getChargeId()), eq(new BigDecimal("126200")),
                anyString());
        assertEquals(new BigDecimal("439000"), orders.get(0).getTotal(), "the rest at its price without discount");
        assertEquals(0, orders.get(0).getDiscountTotal().signum());
        assertEquals(new BigDecimal("43900"), orders.get(0).getPackDiscountForfeited());
        orders.get(0).getItems().forEach(item -> assertEquals(0, item.getDiscount().signum()));
        verify(service.servicePacks, never()).forfeitPackDiscount(any(), any(), any());

        // The store receives the same as with the kit and as without it: 439 000 − 28 140 of fee.
        complete(orders.get(0));
        when(service.orders.returnWindowClosed(any())).thenReturn(List.of(orders.get(0)));
        service.clock = () -> NOW.plus(Duration.ofDays(7));
        assertEquals(1, service.completeDelivered());
        assertEquals(new BigDecimal("410860.00"), net(store.getId()));
        StoreLedgerEntry commission = booked.stream().filter(entry -> entry.getKind() == LedgerKind.COMMISSION)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("-28140.00"), commission.getAmount(), "Motoria no longer gives a discount away");
    }

    @Test
    void theRefundsOfEveryOrderOfAKitAddUpToTheOneCharge() {
        PartsViews.Purchase purchase = wholeKit(4);
        List<PartsOrder> orders = placed();
        assertTrue(service.paid(purchase.id(), orders.get(0).getChargeId()));

        PartsViews.Order first = service.cancelMine(orders.get(1).getId(), null);
        PartsViews.Order second = service.cancelMine(orders.get(0).getId(), null);

        assertEquals(new BigDecimal("439000"), second.refundAmount(), "what the order costs now");
        assertEquals(0, second.packDiscountLost().signum());
        assertEquals(purchase.total(), first.refundAmount().add(second.refundAmount()));
    }

    @Test
    void anOrderWithoutKitInThePurchaseNeitherLosesNorWithholdsAnything() {
        PartOffer loose = PartsTestData.item(other.getId(), "interior", 60_000, true, List.of());
        when(service.offers.findById(loose.getId())).thenReturn(loose);
        PartsStore third = PartsStore.apply(UUID.randomUUID(), new PartsStore.Profile("Tercera tienda ficticia",
                "Tercera SA", "3101000007", StoreKind.ACCESSORIES, "HEREDIA", "Heredia", "Calle 3", "2222-0003",
                "c@example.cr", null));
        third.approve(null, "bo", NOW);
        PartOffer extra = PartsTestData.item(third.getId(), "interior", 25_000, true, List.of());
        when(service.offers.findById(extra.getId())).thenReturn(extra);
        when(service.stores.findById(third.getId())).thenReturn(third);
        PartsViews.Purchase purchase = service.placePurchase(new PartsRequests.PlacePurchase(List.of(
                cart(DeliveryOption.PICKUP, null, line(tires, 4), line(mats, 1)),
                cart(DeliveryOption.PICKUP, null, line(elsewhere, 1)),
                cart(DeliveryOption.PICKUP, null, new PartsRequests.CartItem(extra.getId(), 1, false, false, null)))));
        List<PartsOrder> orders = placed();
        assertTrue(service.paid(purchase.id(), orders.get(0).getChargeId()));

        PartsViews.Order cancelled = service.cancelMine(orders.get(2).getId(), null);

        assertEquals(new BigDecimal("25000"), cancelled.refundAmount(), "an order outside the kit breaks no kit");
        assertEquals(0, cancelled.packDiscountLost().signum());
        assertEquals(new BigDecimal("395100"), orders.get(0).getTotal(), "the kit keeps its discount");
        verify(service.servicePacks, never()).packDiscountAtStake(any(), any());
    }
}
