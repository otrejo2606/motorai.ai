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
        PartsStore other = PartsStore.apply(UUID.randomUUID(), new PartsStore.Profile("Tienda 4x4 de ejemplo",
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

    private PartsOrder placed() {
        ArgumentCaptor<PartsOrder> saved = ArgumentCaptor.forClass(PartsOrder.class);
        verify(service.orders).persist(saved.capture());
        PartsOrder order = saved.getValue();
        when(service.orders.findForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(service.orders.findById(order.getId())).thenReturn(order);
        return order;
    }

    @Test
    void theKitDiscountGoesOnTheKitLinesOfThisStore() {
        PartsViews.Order view = service.place(cart(DeliveryOption.PICKUP, null, line(tires, 4), line(mats, 1)));
        assertEquals(new BigDecimal("439000"), view.productsTotal());
        assertEquals(new BigDecimal("43900"), view.discountTotal(), "10 % of 394 000 + 45 000");
        assertEquals(new BigDecimal("395100"), view.total());
        assertEquals(new BigDecimal("39400"), view.items().get(0).discount());
        assertEquals(kit.getId(), view.items().get(0).kitId());
        ArgumentCaptor<ChargeRequest> charge = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(service.chargePort).open(charge.capture());
        assertEquals(new BigDecimal("395100"), charge.getValue().amount(), "the buyer pays the discounted total");
    }

    @Test
    void extraUnitsArePaidAtFullPrice() {
        PartsViews.Order view = service.place(cart(DeliveryOption.PICKUP, null, line(tires, 5), line(mats, 1)));
        assertEquals(new BigDecimal("43900"), view.discountTotal(), "only the four tires of the kit");
    }

    @Test
    void theWholeKitOfTheStoreMustBeOrderedAndAvailable() {
        BusinessRuleException missing = assertThrows(BusinessRuleException.class,
                () -> service.place(cart(DeliveryOption.PICKUP, null, line(tires, 4))));
        assertEquals(PartsErrorCodes.PARTS_KIT_INVALID, missing.getCode());
        assertThrows(BusinessRuleException.class,
                () -> service.place(cart(DeliveryOption.PICKUP, null, line(tires, 2), line(mats, 1))),
                "fewer units than the kit");
        PartOffer stranger = PartsTestData.item(store.getId(), "interior", 10_000, true, List.of());
        when(service.offers.findById(stranger.getId())).thenReturn(stranger);
        assertThrows(BusinessRuleException.class, () -> service.place(cart(DeliveryOption.PICKUP, null,
                line(tires, 4), line(mats, 1), line(stranger, 1))), "a product that is not in the kit");
        elsewhere.pause();
        BusinessRuleException unavailable = assertThrows(BusinessRuleException.class,
                () -> service.place(cart(DeliveryOption.PICKUP, null, line(tires, 4), line(mats, 1))));
        assertEquals(PartsErrorCodes.PARTS_KIT_UNAVAILABLE, unavailable.getCode(),
                "an item of another store paused: the kit is not complete");
        elsewhere.activate();
        when(service.kits.findById(kit.getId())).thenReturn(null);
        assertThrows(NotFoundException.class,
                () -> service.place(cart(DeliveryOption.PICKUP, null, line(tires, 4), line(mats, 1))));
        assertEquals(20, tires.getStock(), "nothing was held");
    }

    @Test
    void motoriaGivesTheDiscountFromItsCommissionAndTheRefundReversesEverything() {
        service.place(cart(DeliveryOption.PICKUP, null, line(tires, 4), line(mats, 1)));
        PartsOrder order = placed();
        assertTrue(service.paid(order.getId(), order.getChargeId()));
        order.confirm(null, NOW);
        order.deliver(null, NOW, Duration.ofDays(7));
        when(service.orders.returnWindowClosed(any())).thenReturn(List.of(order));
        service.clock = () -> NOW.plus(Duration.ofDays(7));
        assertEquals(1, service.completeDelivered());

        StoreLedgerEntry sale = booked.stream().filter(entry -> entry.getKind() == LedgerKind.SALE).findFirst()
                .orElseThrow();
        StoreLedgerEntry commission = booked.stream().filter(entry -> entry.getKind() == LedgerKind.COMMISSION)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("395100.00"), sale.getAmount(), "what Motoria collected");
        // Fee 6 % of 394 000 + 10 % of 45 000 = 28 140, minus the 43 900 of the kit: Motoria owes the store 15 760.
        assertEquals(new BigDecimal("15760.00"), commission.getAmount());
        BigDecimal net = sale.getAmount().add(commission.getAmount());
        assertEquals(new BigDecimal("410860.00"), net, "439 000 − 28 140: the same as without the kit");

        StoreSettlement settlement = StoreSettlement.issue(store.getId(), SettlementPeriod.parse("2026-12-2"),
                List.copyOf(booked), NOW);
        assertEquals(new BigDecimal("410860.00"), settlement.getNetAmount());
        assertEquals(new BigDecimal("-15760.00"), settlement.getCommissionTotal(), "net commission of the period");

        service.adminAction(order.getId(), "refund", "Reclamo por garantía", null);
        BigDecimal after = booked.stream().map(StoreLedgerEntry::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, after.signum(), "refund and reversal leave the store at zero");
    }

    @Test
    void aCancelledConfirmedKitOrderPaysTheFullFeeAsPenalty() {
        service.place(cart(DeliveryOption.PICKUP, null, line(tires, 4), line(mats, 1)));
        PartsOrder order = placed();
        assertTrue(service.paid(order.getId(), order.getChargeId()));
        StoreService storeService = mock(StoreService.class);
        when(storeService.myActiveStore()).thenReturn(store);
        service.storeService = storeService;
        service.storeAction(order.getId(), "confirm", null, null);
        service.storeAction(order.getId(), "cancel", "Sin existencia", null);
        StoreLedgerEntry commission = booked.stream().filter(entry -> entry.getKind() == LedgerKind.COMMISSION)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("-28140.00"), commission.getAmount(), "no sale, no discount to give");
    }
}
