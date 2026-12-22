package ai.motoria.parts.service;

import ai.motoria.common.port.PartsForServicesPort;
import ai.motoria.parts.domain.DeliveryOption;
import ai.motoria.parts.domain.OfferStatus;
import ai.motoria.parts.domain.PartBrand;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsKit;
import ai.motoria.parts.domain.PartsOrder;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.PaymentMode;
import ai.motoria.parts.domain.WheelSpec;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.repository.PartBrandRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsKitRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.WheelSpecRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of {@link PartsForServicesPort} (add-servicios-carro): the mixed packs and the products with an
 * installation are placed as ordinary orders of the marketplace under the purchase of the services module, which opens
 * the only charge. Products travel PICKUP or SHIPPING (the first the product allows); an installation in a pack or as
 * an extra line is a service booking of the services module, not the store's own installation.
 */
@ApplicationScoped
public class PartsForServicesPortAdapter implements PartsForServicesPort {

    @Inject
    PartsKitRepository kits;

    @Inject
    PartOfferRepository offers;

    @Inject
    PartsStoreRepository stores;

    @Inject
    PartBrandRepository brands;

    @Inject
    WheelSpecRepository wheelSpecs;

    @Inject
    CategoryService categoryService;

    @Inject
    OrderService orderService;

    @Override
    @Transactional
    public List<Pack> activePacks() {
        return kits.active().stream().filter(PartsKit::isMixed).map(this::pack).toList();
    }

    @Override
    @Transactional
    public Optional<Pack> pack(UUID kitId) {
        return Optional.ofNullable(kitId == null ? null : kits.findById(kitId)).filter(PartsKit::isMixed)
                .map(this::pack);
    }

    @Override
    @Transactional
    public Optional<Product> product(UUID offerId) {
        PartOffer offer = offerId == null ? null : offers.findById(offerId);
        return offer == null ? Optional.empty() : Optional.of(product(offer, categoryService.directory()));
    }

    @Override
    @Transactional
    public Optional<String> bodyType(String makeCode, String modelCode, Integer year) {
        if (makeCode == null || modelCode == null) {
            return Optional.empty();
        }
        return wheelSpecs.find(makeCode, modelCode, year).map(WheelSpec::getBodyType);
    }

    @Override
    @Transactional
    public Placement place(UUID purchaseId, UUID buyerId, List<Line> lines, UUID garageCarId, LocalDate preferredDate) {
        Map<UUID, List<PartsRequests.CartItem>> byStore = new LinkedHashMap<>();
        Map<UUID, DeliveryOption> deliveryByStore = new LinkedHashMap<>();
        for (Line line : lines) {
            PartOffer offer = offers.findById(line.offerId());
            if (offer == null) {
                throw new ai.motoria.common.exception.NotFoundException(
                        ai.motoria.parts.exception.PartsErrorCodes.PARTS_OFFER_UNAVAILABLE, "A product is not available");
            }
            byStore.computeIfAbsent(offer.getStoreId(), id -> new ArrayList<>())
                    .add(new PartsRequests.CartItem(offer.getId(), line.quantity(), false, false, line.kitId()));
            DeliveryOption delivery = offer.isPickup() || offer.isInstallAtStore() ? DeliveryOption.PICKUP
                    : DeliveryOption.SHIPPING;
            // One delivery per store: pickup when every product of the store allows it, otherwise shipping.
            deliveryByStore.merge(offer.getStoreId(), delivery,
                    (first, second) -> first == DeliveryOption.PICKUP && second == DeliveryOption.PICKUP
                            ? DeliveryOption.PICKUP : DeliveryOption.SHIPPING);
        }
        List<PartsRequests.PlaceOrder> requests = new ArrayList<>();
        byStore.forEach((storeId, items) -> requests.add(new PartsRequests.PlaceOrder(items,
                deliveryByStore.get(storeId), PaymentMode.ONLINE, null, preferredDate, garageCarId,
                "Compra desde Servicios para su carro")));
        List<PartsOrder> placed = orderService.placeForServices(purchaseId, buyerId, requests);
        return new Placement(placed.stream().map(PartsOrder::getId).toList(),
                placed.stream().map(PartsOrder::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add),
                placed.stream().map(PartsOrder::getDiscountTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Override
    @Transactional
    public void attachCharge(UUID purchaseId, UUID chargeId) {
        orderService.attachCharge(purchaseId, chargeId);
    }

    @Override
    @Transactional
    public boolean paid(UUID purchaseId, UUID chargeId) {
        return orderService.paid(purchaseId, chargeId);
    }

    @Override
    @Transactional
    public void unpaid(UUID purchaseId, UUID chargeId) {
        orderService.unpaid(purchaseId, chargeId);
    }

    @Override
    @Transactional
    public BigDecimal packDiscountAtStake(UUID purchaseId, UUID kitId) {
        return kitId == null ? BigDecimal.ZERO : orderService.kitDiscountAtStake(purchaseId, List.of(kitId));
    }

    @Override
    @Transactional
    public BigDecimal forfeitPackDiscount(UUID purchaseId, UUID kitId, BigDecimal upTo) {
        return kitId == null ? BigDecimal.ZERO : orderService.forfeitKitDiscount(purchaseId, List.of(kitId), upTo);
    }

    private Pack pack(PartsKit kit) {
        CategoryDirectory directory = categoryService.directory();
        List<PackProduct> products = new ArrayList<>();
        for (PartsKit.Item item : kit.getItems()) {
            PartOffer offer = offers.findById(item.offerId());
            if (offer != null) {
                products.add(new PackProduct(product(offer, directory), item.quantity()));
            }
        }
        return new Pack(kit.getId(), kit.getName(), kit.getDescription(), kit.getDiscountPct(), kit.isActive(),
                kit.getTargetBodyTypes(), products,
                kit.getServices().stream().map(PartsKit.ServiceItem::serviceId).toList(), kit.getSortOrder());
    }

    private Product product(PartOffer offer, CategoryDirectory directory) {
        PartsStore store = stores.findById(offer.getStoreId());
        PartBrand brand = offer.getBrandId() == null ? null : brands.findById(offer.getBrandId());
        boolean installable = directory.rules(offer.getCategory()).map(CategoryDirectory.Rules::installable)
                .orElse(false);
        return new Product(offer.getId(), offer.getStoreId(), store == null ? null : store.getName(),
                offer.title(brand == null ? null : brand.getName()), offer.getCategory(), offer.getPrice(),
                offer.getStock(), offer.getStatus() == OfferStatus.ACTIVE && store != null && store.isActive(),
                installable, offer.getPhotos().isEmpty() ? null : offer.getPhotos().get(0),
                offer.isPickup() || offer.isInstallAtStore(), offer.isShipping());
    }
}
