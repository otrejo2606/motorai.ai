package ai.motoria.parts.service;

import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.PartsForServicesPort;
import ai.motoria.common.port.ServicePackDiscountPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.parts.domain.PartCategory;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsKit;
import ai.motoria.parts.domain.PartsOrder;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.PartsTestData;
import ai.motoria.parts.domain.StoreKind;
import ai.motoria.parts.domain.StoreLedgerEntry;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.repository.PartBrandRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsKitRepository;
import ai.motoria.parts.repository.PartsOrderRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.StoreLedgerRepository;
import ai.motoria.parts.repository.StoreOperatorRepository;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The marketplace side of a mixed pack for the tests of audit S6: a real {@link OrderService} behind the real
 * {@link PartsForServicesPortAdapter}, with in-memory orders and ledger. The pack carries floor mats of one store
 * (₡45 000) and a snorkel of another (₡189 000) with 10 % off: ₡40 500 and ₡170 100.
 */
public final class PartsPackHarness {

    public static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");

    public final OrderService orders = new OrderService();
    public final PartsForServicesPortAdapter port = new PartsForServicesPortAdapter();
    public final UUID kitId;
    public final PartsStore matsStore;
    public final PartsStore snorkelStore;
    private final PartOffer mats;
    private final PartOffer snorkel;
    private final List<PartsOrder> saved = new ArrayList<>();
    private final List<StoreLedgerEntry> booked = new ArrayList<>();
    private Instant now = NOW;

    public PartsPackHarness(UUID buyer, ChargePort chargePort, NotificationPort notifications,
                            ServicePackDiscountPort servicePacks) {
        orders.orders = mock(PartsOrderRepository.class);
        orders.offers = mock(PartOfferRepository.class);
        orders.stores = mock(PartsStoreRepository.class);
        orders.brands = mock(PartBrandRepository.class);
        orders.operators = mock(StoreOperatorRepository.class);
        orders.ledger = mock(StoreLedgerRepository.class);
        orders.kits = mock(PartsKitRepository.class);
        orders.categoryService = mock(CategoryService.class);
        orders.partners = mock(PartnerSchedulingPort.class);
        orders.garage = mock(GarageVehiclesPort.class);
        orders.userContacts = mock(UserContactPort.class);
        orders.currentUser = mock(CurrentUser.class);
        orders.storeService = mock(StoreService.class);
        orders.chargePort = chargePort;
        orders.notifications = notifications;
        orders.servicePacks = servicePacks;
        orders.settings = PartsSettings.of(new BigDecimal("10"), PartsSettings.CommissionBase.PRODUCTS,
                BigDecimal.valueOf(30_000));
        orders.clock = () -> now;
        when(orders.currentUser.id()).thenReturn(buyer);
        when(chargePort.available()).thenReturn(true);
        matsStore = store("Tienda de interiores ficticia", "3101000001");
        snorkelStore = store("Tienda 4x4 de ejemplo", "3101000009");
        mats = PartsTestData.item(matsStore.getId(), "interior", 45_000, true, List.of());
        snorkel = PartsTestData.item(snorkelStore.getId(), "interior", 189_000, true, List.of());
        when(orders.offers.findById(mats.getId())).thenReturn(mats);
        when(orders.offers.findById(snorkel.getId())).thenReturn(snorkel);
        when(orders.categoryService.directory()).thenReturn(new CategoryDirectory(List.of(PartCategory.create(
                "interior", new PartCategory.Data(null, "interior", "interior", "tire", 10, true, false, false,
                        List.of("NEW", "REFURBISHED"), new BigDecimal("10"), List.of(), null)))));
        PartsKit kit = PartsKit.create(new PartsKit.Data("Pack Carro Nuevo", null, new BigDecimal("10"), true, null,
                List.of(), null, null, null, null, List.of(new PartsKit.Item(mats.getId(), 1),
                new PartsKit.Item(snorkel.getId(), 1)), 10, List.of(new PartsKit.ServiceItem(UUID.randomUUID()))));
        kitId = kit.getId();
        when(orders.kits.findById(kitId)).thenReturn(kit);
        doAnswer(call -> saved.add(call.getArgument(0))).when(orders.orders).persist(any(PartsOrder.class));
        when(orders.orders.findById(any(UUID.class))).thenAnswer(call -> saved.stream()
                .filter(order -> order.getId().equals(call.getArgument(0))).findFirst().orElse(null));
        when(orders.orders.findForUpdate(any())).thenAnswer(call -> saved.stream()
                .filter(order -> order.getId().equals(call.getArgument(0))).findFirst());
        when(orders.orders.ofPurchaseForUpdate(any())).thenAnswer(call -> saved.stream()
                .filter(order -> call.getArgument(0).equals(order.getPurchaseId())).toList());
        when(orders.ledger.findEntry(any(), any())).thenAnswer(call -> booked.stream()
                .filter(entry -> entry.getOrderId().equals(call.getArgument(0))
                        && entry.getKind() == call.getArgument(1)).findFirst());
        doAnswer(call -> booked.add(call.getArgument(0))).when(orders.ledger).persist(any(StoreLedgerEntry.class));
        port.offers = orders.offers;
        port.orderService = orders;
    }

    private PartsStore store(String name, String taxId) {
        PartsStore store = PartsStore.apply(UUID.randomUUID(), new PartsStore.Profile(name, "Ficticia SA", taxId,
                StoreKind.ACCESSORIES, "SAN_JOSE", "Escazú", "Calle 1", "2222-0000", "t@example.cr", null));
        store.approve(null, "bo", NOW);
        when(orders.stores.findById(store.getId())).thenReturn(store);
        return store;
    }

    /** Places the products of the pack under the purchase and pays them with the charge: [mats, snorkel]. */
    public List<PartsOrder> placePaid(UUID purchaseId, UUID buyer, UUID chargeId) {
        port.place(purchaseId, buyer, List.of(new PartsForServicesPort.Line(mats.getId(), 1, kitId),
                new PartsForServicesPort.Line(snorkel.getId(), 1, kitId)), null, LocalDate.of(2026, 12, 28));
        port.attachCharge(purchaseId, chargeId);
        if (!port.paid(purchaseId, chargeId)) {
            throw new IllegalStateException("not paid");
        }
        return List.copyOf(saved);
    }

    public PartsViews.Order cancelByBuyer(PartsOrder order) {
        return orders.cancelMine(order.getId(), "Ya no lo necesito");
    }

    /** The store of the order acts on it: confirm, reject, deliver, cancel or return. */
    public PartsViews.Order storeAction(PartsOrder order, String action, String text, Boolean accept) {
        when(orders.storeService.myActiveStore()).thenReturn(order.getStoreId().equals(matsStore.getId())
                ? matsStore : snorkelStore);
        return orders.storeAction(order.getId(), action, text, accept);
    }

    /** Confirms and delivers the order and closes its return window, so it enters the store's account. */
    public void complete(PartsOrder order) {
        storeAction(order, "confirm", null, null);
        storeAction(order, "deliver", null, null);
        now = now.plus(Duration.ofDays(30));
        when(orders.orders.returnWindowClosed(any())).thenReturn(List.of(order));
        orders.completeDelivered();
    }

    /** What the store is owed for its orders: sales, commissions and refunds. */
    public BigDecimal storeNet(UUID storeId) {
        return booked.stream().filter(entry -> entry.getStoreId().equals(storeId)).map(StoreLedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Optional<PartsOrder> order(UUID id) {
        return saved.stream().filter(order -> order.getId().equals(id)).findFirst();
    }
}
