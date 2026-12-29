package ai.motoria.parts.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.PartnerPublicSnapshot;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.ServicePackDiscountPort;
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
 * <p>
 * Audit S6: a kit or pack is discounted only when it is bought complete. When the BUYER gives up a paid order of a
 * purchase (cancels it before the store confirms, or returns it), what remains of the kit in that purchase, products
 * and services, loses its discount and the difference is withheld from the refund: refund = paid for the order − kit
 * discount the rest loses, never below zero (what cannot be withheld stays as discount of the rest). What each store
 * and partner receives does not change. An order closed by the store, by the deadline or by the backoffice is not the
 * buyer's decision: it is refunded whole and the rest keeps its discount.
 */
@ApplicationScoped
public class OrderService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final int MAX_DAYS_AHEAD = 60;
    /** A purchase of several stores (a kit of Motoria): at most this many orders under one charge. */
    static final int MAX_STORES_PER_PURCHASE = 5;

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

    @Inject
    ServicePackDiscountPort servicePacks;

    Supplier<Instant> clock = Instant::now;

    // ---------- buyer ----------

    @Transactional
    @Audited
    public PartsViews.Order place(PartsRequests.PlaceOrder request) {
        return placeAll(List.of(request)).orders().get(0);
    }

    /**
     * add-accesorios-compatibles (design D5): the checkout of several stores at once, one order per store and ONE
     * charge for all of them, so a kit of Motoria spanning stores is bought complete or not at all. Online only.
     */
    @Transactional
    @Audited
    public PartsViews.Purchase placePurchase(PartsRequests.PlacePurchase request) {
        return placeAll(request.orders());
    }

    /** What one order of the checkout needs once its request was checked. */
    private record Planned(PartsRequests.PlaceOrder request, PartsStore store, PaymentMode mode,
                           Map<UUID, PartOffer> byId) {
    }

    /**
     * add-servicios-carro: the products of a mixed pack or of a product with its installation, placed by the car
     * services module under its own purchase. The orders join {@code purchaseId} and wait for the payment of the
     * charge that module opens for products and services together; no charge is opened here.
     */
    @Transactional
    public List<PartsOrder> placeForServices(UUID purchaseId, UUID buyer, List<PartsRequests.PlaceOrder> requests) {
        if (requests.isEmpty() || requests.size() > MAX_STORES_PER_PURCHASE) {
            throw invalid("orders");
        }
        Instant now = clock.get();
        List<Planned> plans = plans(requests, buyer, true);
        Map<UUID, BigDecimal> discounts = kitDiscounts(plans, true);
        List<PartsOrder> placed = new ArrayList<>();
        for (Planned plan : plans) {
            PartsOrder order = persistOrder(plan, buyer, discounts, now);
            order.joinPurchase(purchaseId);
            placed.add(order);
            Log.infov("parts.order.placed order={0} store={1} purchase={2} (servicios)", order.getId(),
                    order.getStoreId(), purchaseId);
        }
        return placed;
    }

    /** add-servicios-carro: the charge the car services module opened pays these orders. */
    @Transactional
    public void attachCharge(UUID purchaseId, UUID chargeId) {
        orders.ofPurchaseForUpdate(purchaseId).forEach(order -> order.attachCharge(chargeId));
    }

    private List<Planned> plans(List<PartsRequests.PlaceOrder> requests, UUID buyer, boolean group) {
        List<Planned> plans = new ArrayList<>();
        Set<UUID> storesSeen = new HashSet<>();
        for (PartsRequests.PlaceOrder request : requests) {
            Planned plan = plan(request, buyer, group);
            if (!storesSeen.add(plan.store().getId())) {
                throw new BusinessRuleException(PartsErrorCodes.PARTS_ORDER_MIXED_STORES,
                        "One order and one payment per store");
            }
            plans.add(plan);
        }
        return plans;
    }

    private PartsViews.Purchase placeAll(List<PartsRequests.PlaceOrder> requests) {
        UUID buyer = currentUser.id();
        Instant now = clock.get();
        boolean group = requests.size() > 1;
        if (requests.isEmpty() || requests.size() > MAX_STORES_PER_PURCHASE) {
            throw invalid("orders");
        }
        List<Planned> plans = plans(requests, buyer, group);
        Map<UUID, BigDecimal> discounts = kitDiscounts(plans);
        List<PartsOrder> placed = new ArrayList<>();
        for (Planned plan : plans) {
            placed.add(persistOrder(plan, buyer, discounts, now));
        }
        UUID purchaseId = group ? UUID.randomUUID() : null;
        String checkoutUrl = null;
        String chargeStatus = null;
        if (plans.get(0).mode() == PaymentMode.ONLINE) {
            BigDecimal total = placed.stream().map(PartsOrder::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            String what = group
                    ? "Compra " + String.join(", ", placed.stream().map(PartsOrder::getCode).toList())
                    : "Pedido " + placed.get(0).getCode() + " · " + plans.get(0).store().getName();
            placed.forEach(order -> {
                if (group) {
                    order.joinPurchase(purchaseId);
                }
            });
            ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.PARTS_ORDER,
                    group ? purchaseId : placed.get(0).getId(), buyer, total, placed.get(0).getCurrency(),
                    cut(what, 160)));
            placed.forEach(order -> order.attachCharge(charge.id()));
            checkoutUrl = charge.checkoutUrl();
            chargeStatus = charge.status();
        } else {
            notifyStore(placed.get(0), "Nuevo pedido " + placed.get(0).getCode() + " (pago en la tienda)");
        }
        List<PartsViews.Order> views = new ArrayList<>();
        for (int index = 0; index < placed.size(); index++) {
            PartsOrder order = placed.get(index);
            Log.infov("parts.order.placed order={0} store={1} mode={2} total={3} purchase={4}", order.getId(),
                    order.getStoreId(), order.getPaymentMode(), order.getTotal(), purchaseId);
            views.add(PartsViewMapper.order(order, plans.get(index).store(), null, chargeStatus, checkoutUrl, null,
                    now));
        }
        return new PartsViews.Purchase(purchaseId, views,
                placed.stream().map(PartsOrder::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add),
                placed.stream().map(PartsOrder::getDiscountTotal).reduce(BigDecimal.ZERO, BigDecimal::add),
                checkoutUrl);
    }

    /** Checks one order of the checkout: products, one store, payment mode, limits. Nothing is written yet. */
    private Planned plan(PartsRequests.PlaceOrder request, UUID buyer, boolean group) {
        LocalDate today = LocalDate.ofInstant(clock.get(), settings.zone());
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
        if (group && mode != PaymentMode.ONLINE) {
            // One charge pays every order of the purchase: there is nothing to pay at a store.
            throw invalid("paymentMode");
        }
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
        return new Planned(request, store, mode, byId);
    }

    /** Builds, holds the stock of and saves one order of the checkout, with the kit discounts that apply. */
    private PartsOrder persistOrder(Planned plan, UUID buyer, Map<UUID, BigDecimal> discounts, Instant now) {
        PartsRequests.PlaceOrder request = plan.request();
        Map<UUID, PartOffer> byId = plan.byId();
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
            BigDecimal discount = discounts.get(offer.getId());
            drafts.add(new PartsOrderItem.Draft(offer.getId(), offer.getCategory(),
                    offer.title(brand == null ? null : brand.getName()), offer.getCondition(), item.quantity(),
                    offer.getPrice(), install, offer.getInstallPrice(), alignment, offer.getAlignmentPrice(),
                    discount == null ? null : item.kitId(), discount == null ? BigDecimal.ZERO : discount));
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
        // Stock is taken under a row lock, always in the same order (by id) so two carts with the same products cannot
        // block each other.
        byId.values().stream().sorted(java.util.Comparator.comparing(PartOffer::getId)).forEach(offers::lockForStock);
        for (PartsRequests.CartItem item : request.items()) {
            if (!byId.get(item.offerId()).takeStock(item.quantity())) {
                throw new InvalidStateException(PartsErrorCodes.PARTS_OUT_OF_STOCK, "Not enough stock");
            }
        }
        PartsOrder order;
        try {
            order = PartsOrder.place(plan.store().getId(), buyer, new PartsOrder.Terms(plan.mode(),
                    request.delivery(), request.workshopId(), workshopName, request.preferredDate(), shipping, carId,
                    request.note()), drafts, now,
                    plan.mode() == PaymentMode.IN_STORE ? settings.inStoreHold() : settings.confirmWindow());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception.getMessage());
        }
        orders.persist(order);
        return order;
    }

    /**
     * Discount per offer of the lines bought in a kit curated by Motoria (add-accesorios-compatibles, design D5). The
     * kit must be active and available right now (every item active, its store active, enough stock), or the checkout
     * is refused. The discount applies only if EVERY item of the kit, of every store, is in this same checkout (one
     * charge) with at least the kit's quantity; otherwise all its lines go at full price and lose the kit mark. The
     * discount is the kit percentage of the kit's units only (extra units at full price), on the product price (not on
     * installation nor shipping). A line marked with a kit it does not belong to is refused.
     */
    Map<UUID, BigDecimal> kitDiscounts(List<Planned> plans) {
        return kitDiscounts(plans, false);
    }

    Map<UUID, BigDecimal> kitDiscounts(List<Planned> plans, boolean allowMixed) {
        Map<UUID, BigDecimal> discounts = new LinkedHashMap<>();
        Map<UUID, Map<UUID, Integer>> byKit = new LinkedHashMap<>();
        Map<UUID, PartOffer> inCheckout = new LinkedHashMap<>();
        for (Planned plan : plans) {
            inCheckout.putAll(plan.byId());
            for (PartsRequests.CartItem item : plan.request().items()) {
                if (item.kitId() != null) {
                    byKit.computeIfAbsent(item.kitId(), id -> new LinkedHashMap<>())
                            .put(item.offerId(), item.quantity());
                }
            }
        }
        for (Map.Entry<UUID, Map<UUID, Integer>> entry : byKit.entrySet()) {
            PartsKit kit = kits.findById(entry.getKey());
            if (kit == null || !kit.isActive()) {
                throw new NotFoundException(PartsErrorCodes.PARTS_KIT_NOT_FOUND, "Kit not found");
            }
            if (kit.isMixed() && !allowMixed) {
                // add-servicios-carro: a pack with services is bought complete from «Servicios para su carro».
                throw new BusinessRuleException(PartsErrorCodes.PARTS_KIT_INVALID, "The pack includes services");
            }
            Map<UUID, Integer> ordered = new LinkedHashMap<>(entry.getValue());
            Map<UUID, BigDecimal> kitDiscounts = new LinkedHashMap<>();
            boolean complete = true;
            for (PartsKit.Item kitItem : kit.getItems()) {
                PartOffer offer = inCheckout.containsKey(kitItem.offerId()) ? inCheckout.get(kitItem.offerId())
                        : offers.findById(kitItem.offerId());
                PartsStore owner = offer == null ? null : stores.findById(offer.getStoreId());
                if (offer == null || offer.getStatus() != OfferStatus.ACTIVE || offer.getStock() < kitItem.quantity()
                        || owner == null || !owner.isActive()) {
                    throw new BusinessRuleException(PartsErrorCodes.PARTS_KIT_UNAVAILABLE,
                            "An item of the kit is not available");
                }
                Integer quantity = ordered.remove(kitItem.offerId());
                if (quantity == null || quantity < kitItem.quantity()) {
                    complete = false;
                } else {
                    kitDiscounts.put(offer.getId(), kit.discountOf(offer.getPrice()
                            .multiply(BigDecimal.valueOf(kitItem.quantity()))));
                }
            }
            if (!ordered.isEmpty()) {
                // A product marked with a kit it does not belong to.
                throw new BusinessRuleException(PartsErrorCodes.PARTS_KIT_INVALID, "The product is not in the kit");
            }
            if (complete) {
                discounts.putAll(kitDiscounts);
            } else {
                Log.infov("parts.order.kit_incomplete kit={0}: full price", kit.getId());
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
        if (order.getPurchaseId() != null && order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            // One charge pays the whole purchase (a kit of several stores): cancelling one order before paying
            // cancels all of them and closes the charge, so no order keeps the kit discount alone.
            for (PartsOrder sibling : orders.ofPurchaseForUpdate(order.getPurchaseId())) {
                if (sibling.getStatus() == OrderStatus.PENDING_PAYMENT) {
                    transition(() -> sibling.cancelByBuyer(reason, now));
                    release(sibling);
                }
            }
            if (order.getChargeId() != null) {
                chargePort.closePending(order.getChargeId());
            }
            return view(order, stores.findById(order.getStoreId()), false, now);
        }
        PackLoss loss = packLoss(order);
        transition(() -> order.cancelByBuyer(reason, now));
        release(order);
        if (withhold(order, loss).signum() > 0) {
            notifyBuyer(order, "Reembolso del pedido " + order.getCode(), "Usted canceló el pedido "
                    + order.getCode() + ", que formaba parte de un pack. " + lossExplanation(order));
        }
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
        // A return is the buyer's decision, like a cancellation: the rest of the kit loses its discount (audit S6).
        PackLoss loss = accept ? packLoss(order) : PackLoss.NONE;
        transition(() -> order.resolveReturn(accept, note, now));
        if (accept) {
            release(order);
            boolean withheld = withhold(order, loss).signum() > 0;
            refund(order, "Devolución aceptada");
            notifyBuyer(order, "Devolución del pedido " + order.getCode() + " aceptada",
                    withheld ? "El pedido formaba parte de un pack. " + lossExplanation(order)
                            : order.isRefundRequested() ? "Le devolvemos el pago a su medio de pago."
                            : "Coordine con la tienda.");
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
                    // The exact reverse of the sale: the total may have grown since (a forfeited kit discount).
                    ledger.persist(StoreLedgerEntry.refund(order,
                            ledger.findEntry(order.getId(), LedgerKind.SALE).orElse(null), now));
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

    /**
     * The charge was paid: the store gets the order and the deadline to confirm stock. The reference is an order or a
     * purchase of several stores (add-accesorios-compatibles): a purchase is paid all or nothing, so if any of its
     * orders can no longer take the payment (the buyer cancelled it), none is marked paid, the others expire and the
     * payment module refunds the whole charge.
     */
    @Transactional
    public boolean paid(UUID referenceId, UUID chargeId) {
        List<PartsOrder> group = ordersOf(referenceId);
        if (group.isEmpty()) {
            return false;
        }
        Instant now = clock.get();
        boolean payable = group.stream().allMatch(order -> chargeId.equals(order.getChargeId())
                && order.getStatus() == OrderStatus.PENDING_PAYMENT);
        if (!payable) {
            group.stream().filter(order -> chargeId.equals(order.getChargeId())).forEach(order -> {
                if (order.expire(now)) {
                    release(order);
                }
            });
            Log.warnv("parts.order.paid_refused reference={0}: an order of the purchase is closed", referenceId);
            return false;
        }
        for (PartsOrder order : group) {
            order.markPaid(now, settings.confirmWindow());
            notifyStore(order, "Nuevo pedido pagado " + order.getCode());
            notifyBuyer(order, "Pago del pedido " + order.getCode() + " recibido",
                    "La tienda confirmará la existencia en las próximas "
                            + settings.confirmWindow().toHours() + " horas; si no, le devolvemos el pago.");
            Log.infov("parts.order.paid order={0}", order.getId());
        }
        return true;
    }

    /** The charge expired or failed: the products of the order (or of every order of the purchase) go back to stock. */
    @Transactional
    public void unpaid(UUID referenceId, UUID chargeId) {
        Instant now = clock.get();
        for (PartsOrder order : ordersOf(referenceId)) {
            if (chargeId.equals(order.getChargeId()) && order.expire(now)) {
                release(order);
            }
        }
    }

    /** The order with this id, or the orders of the purchase with this id, locked. */
    private List<PartsOrder> ordersOf(UUID referenceId) {
        Optional<PartsOrder> order = orders.findForUpdate(referenceId);
        return order.<List<PartsOrder>>map(List::of).orElseGet(() -> orders.ofPurchaseForUpdate(referenceId));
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

    // ---------- audit S6: the kit discount of what remains of a purchase ----------

    /**
     * What the rest of the purchase loses if the buyer gives this order up, decided before the order changes.
     *
     * @param rest     the other orders of the purchase, locked
     * @param products kit discount to forfeit from {@code rest}
     * @param services pack discount to forfeit from the service bookings of the purchase
     */
    private record PackLoss(Set<UUID> kits, List<PartsOrder> rest, BigDecimal products, BigDecimal services) {

        static final PackLoss NONE = new PackLoss(Set.of(), List.of(), BigDecimal.ZERO, BigDecimal.ZERO);

        BigDecimal total() {
            return products.add(services);
        }
    }

    /**
     * Locks the rest of the purchase (the bookings first, then the orders: the same order as a cancellation from
     * «Servicios para su carro», so the two cannot block each other) and measures the kit discount at stake, capped to
     * what the buyer paid for this order. The other orders go first; the services take what is left.
     */
    private PackLoss packLoss(PartsOrder order) {
        if (order.getPurchaseId() == null || !order.isPaidOnline() || order.getChargeId() == null) {
            return PackLoss.NONE;
        }
        Set<UUID> kits = order.kitIds();
        if (kits.isEmpty()) {
            return PackLoss.NONE;
        }
        BigDecimal servicesAtStake = whole(servicePacks.packDiscountAtStake(order.getPurchaseId(), kits));
        List<PartsOrder> rest = orders.ofPurchaseForUpdate(order.getPurchaseId()).stream()
                .filter(other -> !other.getId().equals(order.getId())).filter(PartsOrder::holdsKitDiscount).toList();
        BigDecimal productsAtStake = rest.stream().map(other -> other.kitDiscountOf(kits))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal products = productsAtStake.min(order.getTotal());
        BigDecimal services = servicesAtStake.min(order.getTotal().subtract(products));
        return new PackLoss(kits, rest, products, services);
    }

    /**
     * Withholds the loss from the refund of the order just closed and makes the rest forfeit exactly that much.
     *
     * @return what was withheld (zero when the order is not refunded or nothing was at stake)
     */
    private BigDecimal withhold(PartsOrder order, PackLoss loss) {
        if (loss.total().signum() <= 0 || !order.isRefundRequested()) {
            return BigDecimal.ZERO;
        }
        BigDecimal withheld = order.withholdPackDiscount(loss.total());
        BigDecimal pending = withheld;
        BigDecimal products = loss.products().min(withheld);
        for (PartsOrder other : loss.rest()) {
            BigDecimal part = other.forfeitKitDiscount(loss.kits(), products);
            products = products.subtract(part);
            pending = pending.subtract(part);
        }
        if (pending.signum() > 0) {
            pending = pending.subtract(whole(servicePacks.forfeitPackDiscount(order.getPurchaseId(), loss.kits(),
                    pending)));
        }
        if (pending.signum() != 0) {
            // Cannot happen while the purchase is locked; if it does, the buyer was withheld more than the rest lost.
            Log.errorv("parts.order.pack_discount_mismatch order={0} purchase={1} unassigned={2}: manual review"
                    + " required", order.getId(), order.getPurchaseId(), pending);
        }
        Log.infov("parts.order.pack_discount_lost order={0} purchase={1} lost={2} refund={3}", order.getId(),
                order.getPurchaseId(), withheld, order.getRefundAmount());
        return withheld;
    }

    private static String lossExplanation(PartsOrder order) {
        return "El descuento del pack solo aplica al comprarlo completo, por lo que los productos y servicios que"
                + " usted conserva vuelven a su precio sin descuento. Usted pagó " + colones(order.getTotal())
                + " por este pedido, se descuentan " + colones(order.getPackDiscountLost())
                + " del descuento que pierde el resto del pack y "
                + (order.getRefundAmount().signum() > 0
                ? "se le reembolsan " + colones(order.getRefundAmount()) + " a su medio de pago."
                : "no queda monto por reembolsar.");
    }

    /**
     * add-servicios-carro (audit S6): the kit discount the paid orders of the purchase still carry, locked. Called by
     * the car services module when the customer cancels a service of the pack.
     */
    @Transactional
    public BigDecimal kitDiscountAtStake(UUID purchaseId, java.util.Collection<UUID> kits) {
        return orders.ofPurchaseForUpdate(purchaseId).stream().map(order -> order.kitDiscountOf(kits))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** add-servicios-carro (audit S6): the orders of the purchase forfeit up to {@code upTo} of their kit discount. */
    @Transactional
    public BigDecimal forfeitKitDiscount(UUID purchaseId, java.util.Collection<UUID> kits, BigDecimal upTo) {
        BigDecimal forfeited = BigDecimal.ZERO;
        if (upTo == null || upTo.signum() <= 0) {
            return forfeited;
        }
        for (PartsOrder order : orders.ofPurchaseForUpdate(purchaseId)) {
            BigDecimal part = order.forfeitKitDiscount(kits, upTo.subtract(forfeited));
            if (part.signum() > 0) {
                Log.infov("parts.order.pack_discount_forfeited order={0} purchase={1} amount={2}", order.getId(),
                        purchaseId, part);
            }
            forfeited = forfeited.add(part);
        }
        return forfeited;
    }

    private static BigDecimal whole(BigDecimal amount) {
        return amount == null || amount.signum() <= 0 ? BigDecimal.ZERO
                : amount.setScale(0, java.math.RoundingMode.DOWN);
    }

    private static String colones(BigDecimal amount) {
        return "₡" + amount.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    // ---------- internals ----------

    private void release(PartsOrder order) {
        List<PartsOrderItem> items = new ArrayList<>(order.getItems());
        items.sort(java.util.Comparator.comparing(PartsOrderItem::getOfferId));
        for (PartsOrderItem item : items) {
            PartOffer offer = offers.findById(item.getOfferId());
            if (offer != null) {
                offers.lockForStock(offer);
                offer.releaseStock(item.getQuantity());
            }
        }
    }

    /**
     * Asks the payment module to give the money back. The payment module keeps the refund (REFUND_PENDING, queued
     * behind another refund of the same charge if there is one) and sends it to the provider after this transaction
     * commits, retrying by itself: a provider that is down never undoes the cancellation.
     * <p>
     * Only a refusal of the payment module is caught (the charge is unknown or has nothing left to give back): it does
     * not doom this transaction ({@code ChargePort#refundPaid} does not roll back on it), the order keeps
     * refundRequested and the error asks for a manual review. Anything else (the database failed) fails the whole
     * operation, so nothing is half done.
     */
    private void refund(PartsOrder order, String reason) {
        if (!order.isRefundRequested() || order.getChargeId() == null) {
            return;
        }
        try {
            if (order.getPurchaseId() != null) {
                // The charge paid several orders: give back only this one, less the kit discount its cancellation
                // by the buyer makes the rest of the purchase lose.
                chargePort.refundPaid(order.getChargeId(), order.getRefundAmount(), reason);
            } else {
                chargePort.refundPaid(order.getChargeId(), reason);
            }
        } catch (MotoriaException exception) {
            Log.errorv("parts.order.refund_refused order={0} charge={1} code={2}: manual review required",
                    order.getId(), order.getChargeId(), exception.getCode());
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
