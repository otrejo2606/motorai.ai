package ai.motoria.parts.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.PartnerPublicSnapshot;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.parts.domain.DeliveryOption;
import ai.motoria.parts.domain.LedgerKind;
import ai.motoria.parts.domain.OfferStatus;
import ai.motoria.parts.domain.OrderStatus;
import ai.motoria.parts.domain.PartBrand;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsOrder;
import ai.motoria.parts.domain.PartsKit;
import ai.motoria.parts.domain.PartsOrderItem;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.PaymentMode;
import ai.motoria.parts.domain.StoreLedgerEntry;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.repository.PartBrandRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsKitRepository;
import ai.motoria.parts.repository.PartsOrderRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.StoreLedgerRepository;
import ai.motoria.parts.repository.StoreOperatorRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Orders of the marketplace (add-marketplace-accesorios). The buyer checks out the cart of one store: the products are
 * held (stock) and, online, a charge of the payment module is opened (bank-agnostic: only {@link ChargePort}); the store
 * is told once it is paid (or at once when paid at the store) and must confirm stock before the deadline or the order
 * is cancelled and refunded. The store marks it delivered or installed; the buyer may ask to return products not
 * installed within the return window, and when the window closes the order completes and its sale, Motoria's
 * commission per category and any refund enter the store's account for the next settlement.
 */
@ApplicationScoped
public class OrderService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final int MAX_DAYS_AHEAD = 60;

    @Inject
    PartsOrderRepository orders;

    @Inject
    PartOfferRepository offers;

    @Inject
    PartsStoreRepository stores;

    @Inject
    PartBrandRepository brands;

    @Inject
    StoreOperatorRepository operators;

    @Inject
    StoreLedgerRepository ledger;

    @Inject
    PartsKitRepository kits;

    @Inject
    StoreService storeService;

    @Inject
    CategoryService categoryService;

    @Inject
    PartnerSchedulingPort partners;

    @Inject
    GarageVehiclesPort garage;

    @Inject
    ChargePort chargePort;

    @Inject
    NotificationPort notifications;

    @Inject
    UserContactPort userContacts;

    @Inject
    CurrentUser currentUser;

    @Inject
    PartsSettings settings;

    Supplier<Instant> clock = Instant::now;

    // ---------- buyer ----------

    @Transactional
    @Audited
    public PartsViews.Order place(PartsRequests.PlaceOrder request) {
        UUID buyer = currentUser.id();
        Instant now = clock.get();
        LocalDate today = settings.today();
        if (request.items().size() > settings.maxItems()) {
            throw invalid("items");
        }
        if (request.preferredDate().isBefore(today) || request.preferredDate().isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw invalid("preferredDate");
        }
        Set<UUID> seen = new HashSet<>();
        Map<UUID, PartOffer> byId = new LinkedHashMap<>();
        for (PartsRequests.CartItem item : request.items()) {
            if (!seen.add(item.offerId())) {
                throw invalid("items");
            }
            PartOffer offer = offers.findById(item.offerId());
            if (offer == null || offer.getStatus() != OfferStatus.ACTIVE) {
                throw new NotFoundException(PartsErrorCodes.PARTS_OFFER_UNAVAILABLE, "A product is not available");
            }
            byId.put(offer.getId(), offer);
        }
        Set<UUID> storeIds = new HashSet<>();
        byId.values().forEach(offer -> storeIds.add(offer.getStoreId()));
        if (storeIds.size() != 1) {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_ORDER_MIXED_STORES,
                    "One order and one payment per store");
        }
        PartsStore store = stores.findById(storeIds.iterator().next());
        if (store == null || !store.isActive()) {
            throw new NotFoundException(PartsErrorCodes.PARTS_OFFER_UNAVAILABLE, "The store is not available");
        }
        PaymentMode mode = request.paymentMode() == null ? PaymentMode.ONLINE : request.paymentMode();
        if (mode == PaymentMode.IN_STORE && !store.isPayInStore()) {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_PAY_IN_STORE_DISABLED,
                    "The store does not take payment at the store");
        }
        if (mode == PaymentMode.IN_STORE) {
            // Paying at the store holds stock without any payment: few open orders per buyer, one per store.
            orders.lockBuyer(buyer);
            if (orders.openInStore(buyer, store.getId()) >= settings.maxOpenInStorePerStore()
                    || orders.openInStore(buyer, null) >= settings.maxOpenInStore()) {
                throw new BusinessRuleException(PartsErrorCodes.PARTS_IN_STORE_LIMIT,
                        "Too many open orders to pay at the store; pick them up or cancel one first",
                        List.of(String.valueOf(settings.maxOpenInStore()),
                                String.valueOf(settings.maxOpenInStorePerStore())));
            }
        }
        if (mode == PaymentMode.ONLINE && !chargePort.available()) {
            throw new InvalidStateException(PartsErrorCodes.PARTS_PAYMENT_UNAVAILABLE, "Online payment unavailable");
        }
        Map<UUID, BigDecimal> discounts = kitDiscounts(request.items(), byId, store.getId());
        CategoryDirectory directory = categoryService.directory();
        Map<UUID, PartBrand> brandById = new LinkedHashMap<>();
        brands.all().forEach(brand -> brandById.put(brand.getId(), brand));
        List<PartsOrderItem.Draft> drafts = new ArrayList<>();
        BigDecimal shipping = BigDecimal.ZERO;
        boolean anyInstall = false;
        for (PartsRequests.CartItem item : request.items()) {
            PartOffer offer = byId.get(item.offerId());
            boolean install = item.install() && request.delivery() == DeliveryOption.STORE_INSTALL;
            if (install && !offer.isInstallAtStore()) {
                throw invalid("install");
            }
            if (!install && !deliverable(offer, request.delivery(), directory)) {
                throw invalid("delivery");
            }
            anyInstall |= install;
            boolean alignment = install && item.alignment() && offer.getTire() != null;
            if (request.delivery() == DeliveryOption.SHIPPING && offer.getShippingPrice() != null) {
                shipping = shipping.max(offer.getShippingPrice());
            }
            PartBrand brand = brandById.get(offer.getBrandId());
            drafts.add(new PartsOrderItem.Draft(offer.getId(), offer.getCategory(),
                    offer.title(brand == null ? null : brand.getName()), offer.getCondition(), item.quantity(),
                    offer.getPrice(), install, offer.getInstallPrice(), alignment, offer.getAlignmentPrice(),
                    item.kitId(), discounts.getOrDefault(offer.getId(), BigDecimal.ZERO)));
        }
        if (request.delivery() == DeliveryOption.STORE_INSTALL && !anyInstall) {
            throw invalid("delivery");
        }
        String workshopName = null;
        if (request.delivery() == DeliveryOption.PARTNER_WORKSHOP) {
            PartnerPublicSnapshot workshop = request.workshopId() == null ? null
                    : partners.findPartner(request.workshopId()).orElse(null);
            if (workshop == null) {
                throw new NotFoundException(PartsErrorCodes.PARTS_WORKSHOP_NOT_FOUND, "Partner workshop not found");
            }
            workshopName = workshop.name();
        }
        UUID carId = request.garageCarId() == null ? null : garage.carsOf(buyer).stream()
                .filter(car -> car.id().equals(request.garageCarId())).map(GarageVehiclesPort.GarageVehicle::id)
                .findFirst().orElse(null);
        for (PartsRequests.CartItem item : request.items()) {
            if (!byId.get(item.offerId()).takeStock(item.quantity())) {
                throw new InvalidStateException(PartsErrorCodes.PARTS_OUT_OF_STOCK, "Not enough stock");
            }
        }
        PartsOrder order;
        try {
            order = PartsOrder.place(store.getId(), buyer, new PartsOrder.Terms(mode, request.delivery(),
                    request.workshopId(), workshopName, request.preferredDate(), shipping, carId, request.note()),
                    drafts, now, mode == PaymentMode.IN_STORE ? settings.inStoreHold() : settings.confirmWindow());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception.getMessage());
        }
        orders.persist(order);
        String checkoutUrl = null;
        String chargeStatus = null;
        if (mode == PaymentMode.ONLINE) {
            ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.PARTS_ORDER, order.getId(), buyer,
                    order.getTotal(), order.getCurrency(), "Pedido " + order.getCode() + " · " + store.getName()));
            order.attachCharge(charge.id());
            checkoutUrl = charge.checkoutUrl();
            chargeStatus = charge.status();
        } else {
            notifyStore(order, "Nuevo pedido " + order.getCode() + " (pago en la tienda)");
        }
        Log.infov("parts.order.placed order={0} store={1} mode={2} total={3}", order.getId(), store.getId(), mode,
                order.getTotal());
        return PartsViewMapper.order(order, store, null, chargeStatus, checkoutUrl, null, now);
    }

    /**
     * Discount per offer of the lines bought in a kit curated by Motoria (add-accesorios-compatibles, design D5). The
     * kit must be active and complete right now (every item active, store active, enough stock); every item of the
     * kit sold by this store must be in the order, marked with the kit, with at least the kit's quantity. The discount
     * is the kit percentage of the kit's units only (extra units at full price), on the product price (not on
     * installation nor shipping). Items of the kit from other stores go in their own orders.
     */
    Map<UUID, BigDecimal> kitDiscounts(List<PartsRequests.CartItem> items, Map<UUID, PartOffer> byId, UUID storeId) {
        Map<UUID, BigDecimal> discounts = new LinkedHashMap<>();
        Map<UUID, List<PartsRequests.CartItem>> byKit = new LinkedHashMap<>();
        for (PartsRequests.CartItem item : items) {
            if (item.kitId() != null) {
                byKit.computeIfAbsent(item.kitId(), id -> new ArrayList<>()).add(item);
            }
        }
        for (Map.Entry<UUID, List<PartsRequests.CartItem>> entry : byKit.entrySet()) {
            PartsKit kit = kits.findById(entry.getKey());
            if (kit == null || !kit.isActive()) {
                throw new NotFoundException(PartsErrorCodes.PARTS_KIT_NOT_FOUND, "Kit not found");
            }
            Map<UUID, Integer> ordered = new LinkedHashMap<>();
            entry.getValue().forEach(item -> ordered.put(item.offerId(), item.quantity()));
            for (PartsKit.Item kitItem : kit.getItems()) {
                PartOffer offer = byId.containsKey(kitItem.offerId()) ? byId.get(kitItem.offerId())
                        : offers.findById(kitItem.offerId());
                PartsStore owner = offer == null ? null : offer.getStoreId().equals(storeId) ? null
                        : stores.findById(offer.getStoreId());
                if (offer == null || offer.getStatus() != OfferStatus.ACTIVE || offer.getStock() < kitItem.quantity()
                        || !offer.getStoreId().equals(storeId) && (owner == null || !owner.isActive())) {
                    throw new BusinessRuleException(PartsErrorCodes.PARTS_KIT_UNAVAILABLE,
                            "An item of the kit is not available");
                }
                if (offer.getStoreId().equals(storeId)) {
                    Integer quantity = ordered.remove(kitItem.offerId());
                    if (quantity == null || quantity < kitItem.quantity()) {
                        throw new BusinessRuleException(PartsErrorCodes.PARTS_KIT_INVALID,
                                "Every item of the kit of this store goes in the order");
                    }
                    discounts.put(offer.getId(), kit.discountOf(offer.getPrice()
                            .multiply(BigDecimal.valueOf(kitItem.quantity()))));
                }
            }
            if (!ordered.isEmpty()) {
                // A product marked with a kit it does not belong to.
                throw new BusinessRuleException(PartsErrorCodes.PARTS_KIT_INVALID, "The product is not in the kit");
            }
        }
        return discounts;
    }

    /** Whether a product can travel with this delivery (installation at the store is checked apart). */
    static boolean deliverable(PartOffer offer, DeliveryOption delivery, CategoryDirectory directory) {
        return switch (delivery) {
            case STORE_INSTALL, PICKUP -> offer.isPickup() || offer.isInstallAtStore();
            case SHIPPING -> offer.isShipping();
            case PARTNER_WORKSHOP -> (offer.isPickup() || offer.isShipping())
                    && directory.rules(offer.getCategory()).map(CategoryDirectory.Rules::installable).orElse(false);
        };
    }

    @Transactional
    public List<PartsViews.Order> mine() {
        Instant now = clock.get();
        return orders.ofBuyer(currentUser.id()).stream()
                .map(order -> view(order, stores.findById(order.getStoreId()), false, now)).toList();
    }

    @Transactional
    public PartsViews.Order mineOne(UUID id) {
        PartsOrder order = buyerOrder(id);
        return view(order, stores.findById(order.getStoreId()), false, clock.get());
    }

    @Transactional
    @Audited
    public PartsViews.Order cancelMine(UUID id, String reason) {
        PartsOrder order = buyerOrder(id);
        Instant now = clock.get();
        transition(() -> order.cancelByBuyer(reason, now));
        release(order);
        refund(order, "Cancelado por el comprador");
        notifyStore(order, "El comprador canceló el pedido " + order.getCode());
        return view(order, stores.findById(order.getStoreId()), false, now);
    }

    @Transactional
    @Audited
    public PartsViews.Order requestReturn(UUID id, String reason) {
        PartsOrder order = buyerOrder(id);
        Instant now = clock.get();
        transition(() -> order.requestReturn(reason, now));
        notifyStore(order, "Solicitud de devolución del pedido " + order.getCode());
        return view(order, stores.findById(order.getStoreId()), false, now);
    }

    private PartsOrder buyerOrder(UUID id) {
        PartsOrder order = orders.findById(id);
        if (order == null || !order.getBuyerId().equals(currentUser.id())) {
            throw new NotFoundException(PartsErrorCodes.PARTS_ORDER_NOT_FOUND, "Order not found");
        }
        return order;
    }

    // ---------- store ----------

    @Transactional
    public List<PartsViews.Order> storeOrders(OrderStatus status) {
        PartsStore store = storeService.store(storeService.myStoreId());
        Instant now = clock.get();
        return orders.ofStore(store.getId(), status == null ? List.of() : List.of(status)).stream()
                .map(order -> view(order, store, true, now)).toList();
    }

    @Transactional
    @Audited
    public PartsViews.Order storeAction(UUID id, String action, String text, Boolean accept) {
        PartsStore store = storeService.myActiveStore();
        PartsOrder order = orders.findById(id);
        if (order == null || !order.getStoreId().equals(store.getId())
                || order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            throw new NotFoundException(PartsErrorCodes.PARTS_ORDER_NOT_FOUND, "Order not found");
        }
        Instant now = clock.get();
        switch (action) {
            case "confirm" -> {
                transition(() -> order.confirm(text, now));
                notifyBuyer(order, "Pedido " + order.getCode() + " confirmado",
                        "La tienda confirmó la existencia. Fecha preferida: " + DAY.format(order.getPreferredDate())
                                + ".");
            }
            case "reject" -> {
                transition(() -> order.reject(text, now));
                release(order);
                refund(order, "Rechazado por la tienda");
                notifyBuyer(order, "Pedido " + order.getCode() + " rechazado", "Motivo: " + order.getReason()
                        + (order.isRefundRequested() ? ". Le devolvemos el pago a su medio de pago." : "."));
            }
            case "deliver" -> {
                transition(() -> order.deliver(text, now, settings.returnWindow()));
                notifyBuyer(order, "Pedido " + order.getCode() + " entregado",
                        "Si algún producto no instalado no le sirve, puede pedir la devolución en "
                                + settings.returnDays() + " días, sin usar y en su empaque.");
            }
            case "cancel" -> {
                transition(() -> order.cancelByStore(text, now));
                Log.warnv("parts.order.store_cancelled_after_confirm order={0} store={1}", order.getId(),
                        store.getId());
                // A store that confirms and then cancels may be closing the sale outside the platform: the fee it
                // would have paid is charged anyway (P7), once per order.
                bookCommission(order, store, categoryService.directory(), now, false);
                release(order);
                refund(order, "Cancelado por la tienda");
                notifyBuyer(order, "Pedido " + order.getCode() + " cancelado", "Motivo: " + order.getReason()
                        + (order.isRefundRequested() ? ". Le devolvemos el pago a su medio de pago." : "."));
            }
            case "return" -> resolveReturn(order, Boolean.TRUE.equals(accept), text, now);
            default -> throw invalid("action");
        }
        return view(order, store, true, now);
    }

    private void resolveReturn(PartsOrder order, boolean accept, String note, Instant now) {
        transition(() -> order.resolveReturn(accept, note, now));
        if (accept) {
            release(order);
            refund(order, "Devolución aceptada");
            notifyBuyer(order, "Devolución del pedido " + order.getCode() + " aceptada",
                    order.isRefundRequested() ? "Le devolvemos el pago a su medio de pago." : "Coordine con la tienda.");
        } else {
            notifyBuyer(order, "Devolución del pedido " + order.getCode() + " no aceptada",
                    note == null ? "La tienda no aceptó la devolución." : note);
        }
    }

    // ---------- backoffice ----------

    @Transactional
    public PageResponse<PartsViews.Order> search(UUID storeId, OrderStatus status, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        Instant now = clock.get();
        List<PartsOrder> rows = orders.search(storeId, status, Math.max(0, page), safeSize);
        Map<UUID, PartsStore> byId = new LinkedHashMap<>();
        stores.byIds(rows.stream().map(PartsOrder::getStoreId).distinct().toList())
                .forEach(store -> byId.put(store.getId(), store));
        return new PageResponse<>(rows.stream().map(order -> view(order, byId.get(order.getStoreId()), true, now))
                .toList(), page, safeSize, orders.countSearch(storeId, status));
    }

    @Transactional
    @Audited
    public PartsViews.Order adminAction(UUID id, String action, String text, Boolean accept) {
        PartsOrder order = orders.findById(id);
        if (order == null) {
            throw new NotFoundException(PartsErrorCodes.PARTS_ORDER_NOT_FOUND, "Order not found");
        }
        Instant now = clock.get();
        switch (action) {
            case "return" -> resolveReturn(order, Boolean.TRUE.equals(accept), text, now);
            case "refund" -> {
                transition(() -> order.refundCompleted(text, now));
                StoreLedgerEntry commission = ledger.findEntry(order.getId(), LedgerKind.COMMISSION).orElse(null);
                if (order.isPaidOnline()) {
                    ledger.persist(StoreLedgerEntry.refund(order, now));
                }
                if (commission != null) {
                    ledger.persist(StoreLedgerEntry.commissionReversal(commission, now));
                }
                refund(order, "Reembolso del backoffice");
                notifyBuyer(order, "Reembolso del pedido " + order.getCode(),
                        "Motoria le devuelve el pago del pedido. Motivo: " + order.getReason());
            }
            default -> throw invalid("action");
        }
        return view(order, stores.findById(order.getStoreId()), true, now);
    }

    // ---------- payment module and jobs ----------

    /** The charge was paid: the store gets the order and the deadline to confirm stock. */
    @Transactional
    public boolean paid(UUID orderId, UUID chargeId) {
        return orders.findForUpdate(orderId).map(order -> {
            if (!chargeId.equals(order.getChargeId()) || !order.markPaid(clock.get(), settings.confirmWindow())) {
                return false;
            }
            notifyStore(order, "Nuevo pedido pagado " + order.getCode());
            notifyBuyer(order, "Pago del pedido " + order.getCode() + " recibido",
                    "La tienda confirmará la existencia en las próximas "
                            + settings.confirmWindow().toHours() + " horas; si no, le devolvemos el pago.");
            Log.infov("parts.order.paid order={0}", orderId);
            return true;
        }).orElse(false);
    }

    /** The charge expired or failed: the products go back to stock. */
    @Transactional
    public void unpaid(UUID orderId, UUID chargeId) {
        orders.findForUpdate(orderId).ifPresent(order -> {
            if (chargeId.equals(order.getChargeId()) && order.expire(clock.get())) {
                release(order);
            }
        });
    }

    /** Cancels and refunds the orders whose store did not confirm stock in time. */
    @Transactional
    public int timeOutUnconfirmed() {
        Instant now = clock.get();
        int count = 0;
        for (PartsOrder order : orders.unconfirmedBefore(now)) {
            if (order.timeOut(now)) {
                release(order);
                refund(order, "La tienda no confirmó a tiempo");
                notifyBuyer(order, "Pedido " + order.getCode() + " cancelado",
                        "La tienda no confirmó la existencia a tiempo."
                                + (order.isRefundRequested() ? " Le devolvemos el pago a su medio de pago." : ""));
                notifyStore(order, "Pedido " + order.getCode() + " cancelado por falta de confirmación");
                count++;
            }
        }
        return count;
    }

    /** Completes the delivered orders whose return window closed and books them in the stores' accounts. */
    @Transactional
    public int completeDelivered() {
        Instant now = clock.get();
        CategoryDirectory directory = categoryService.directory();
        int count = 0;
        for (PartsOrder order : orders.returnWindowClosed(now)) {
            if (order.complete(now)) {
                book(order, stores.findById(order.getStoreId()), directory, now);
                count++;
            }
        }
        return count;
    }

    /** SALE (online only) and COMMISSION per category of the store. */
    void book(PartsOrder order, PartsStore store, CategoryDirectory directory, Instant now) {
        if (order.isPaidOnline() && ledger.findEntry(order.getId(), LedgerKind.SALE).isEmpty()) {
            ledger.persist(StoreLedgerEntry.sale(order, now));
        }
        bookCommission(order, store, directory, now, true);
    }

    /**
     * COMMISSION per category of the store, once per order (idempotent): for a completed order and, as a penalty, for
     * a confirmed order the store cancelled.
     */
    void bookCommission(PartsOrder order, PartsStore store, CategoryDirectory directory, Instant now) {
        bookCommission(order, store, directory, now, false);
    }

    /**
     * @param sale true for a completed order: Motoria's fee is booked net of the kit discount it gave the buyer
     *             (add-accesorios-compatibles D5), so the store receives the same as without the kit; a penalty for a
     *             cancelled order is the full fee (there was no sale to discount).
     */
    void bookCommission(PartsOrder order, PartsStore store, CategoryDirectory directory, Instant now, boolean sale) {
        if (ledger.findEntry(order.getId(), LedgerKind.COMMISSION).isPresent()) {
            return;
        }
        BigDecimal base = BigDecimal.ZERO;
        BigDecimal fee = BigDecimal.ZERO;
        Set<BigDecimal> rates = new HashSet<>();
        for (PartsOrderItem item : order.getItems()) {
            BigDecimal itemBase = settings.commissionBase() == PartsSettings.CommissionBase.TOTAL
                    ? item.getLineProducts().add(item.getLineServices()) : item.getLineProducts();
            BigDecimal categoryDefault = directory.rules(item.getCategory())
                    .map(CategoryDirectory.Rules::commissionPct).orElse(null);
            BigDecimal rate = store.commissionFor(item.getCategory(), categoryDefault,
                    settings.defaultCommissionPct());
            rates.add(rate.stripTrailingZeros());
            base = base.add(itemBase);
            fee = fee.add(StoreLedgerEntry.feeOf(itemBase, rate));
        }
        BigDecimal rate = rates.size() == 1 ? rates.iterator().next() : null;
        if (sale && order.getDiscountTotal().signum() > 0) {
            fee = fee.subtract(order.getDiscountTotal());
            rate = null;
        }
        ledger.persist(StoreLedgerEntry.commission(order, base, rate, fee, now));
    }

    // ---------- internals ----------

    private void release(PartsOrder order) {
        for (PartsOrderItem item : order.getItems()) {
            PartOffer offer = offers.findById(item.getOfferId());
            if (offer != null) {
                offer.releaseStock(item.getQuantity());
            }
        }
    }

    /** Asks the payment module to give the money back; it retries with the provider until it is accepted. */
    private void refund(PartsOrder order, String reason) {
        if (!order.isRefundRequested() || order.getChargeId() == null) {
            return;
        }
        try {
            chargePort.refundPaid(order.getChargeId(), reason);
        } catch (RuntimeException exception) {
            // The order keeps refundRequested; the backoffice sees the charge status and can retry from payments.
            Log.warnv("parts.order.refund_failed order={0} charge={1}: {2}", order.getId(), order.getChargeId(),
                    exception.getMessage());
        }
    }

    private void notifyStore(PartsOrder order, String title) {
        String body = order.getItems().size() + " producto(s), total ₡" + order.getTotal().toPlainString()
                + ". Fecha preferida: " + DAY.format(order.getPreferredDate()) + ".";
        for (UUID operator : operators.userIds(order.getStoreId())) {
            notifications.notify(operator, NotificationPort.NotificationType.PARTS_ORDER, cut(title, 160),
                    cut(body, 600), "/tienda?tab=pedidos");
        }
    }

    private void notifyBuyer(PartsOrder order, String title, String body) {
        notifications.notify(order.getBuyerId(), NotificationPort.NotificationType.PARTS_ORDER, cut(title, 160),
                cut(body, 600), "/accesorios/pedidos");
    }

    private PartsViews.Order view(PartsOrder order, PartsStore store, boolean internal, Instant now) {
        Optional<ChargeSnapshot> charge = order.getChargeId() == null ? Optional.empty()
                : chargePort.find(order.getChargeId());
        BigDecimal commission = internal ? ledger.findEntry(order.getId(), LedgerKind.COMMISSION)
                .map(entry -> entry.getAmount().negate()).orElse(null) : null;
        return PartsViewMapper.order(order, store,
                internal ? userContacts.findContact(order.getBuyerId()).orElse(null) : null,
                charge.map(ChargeSnapshot::status).orElse(null),
                order.getStatus() == OrderStatus.PENDING_PAYMENT ? charge.map(ChargeSnapshot::checkoutUrl).orElse(null)
                        : null, commission, now);
    }

    private static void transition(Runnable change) {
        try {
            change.run();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartsErrorCodes.PARTS_ORDER_STATE, exception.getMessage());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception.getMessage());
        }
    }

    private static InvalidRequestException invalid(String field) {
        return new InvalidRequestException(PartsErrorCodes.PARTS_ORDER_INVALID, field, List.of(field));
    }

    static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max - 1) + "…" : text;
    }
}
