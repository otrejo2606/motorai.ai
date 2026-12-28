package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.PriceBreakdown;
import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.domain.ServiceSettings;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.carservice.repository.CarServiceRepository;
import ai.motoria.carservice.repository.ServiceSettingsRepository;
import ai.motoria.common.domain.GeoPoint;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.GeoPlace;
import ai.motoria.common.port.GeoPlacePort;
import ai.motoria.common.port.PartnerAgendaPort;
import ai.motoria.common.port.PartsForServicesPort;
import ai.motoria.common.port.SellerListingsPort;
import ai.motoria.common.security.CurrentUser;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Public side of «Servicios para su carro» (add-servicios-carro): the services of a category priced for the vehicle,
 * a service, its free slots, the mixed packs, the installation of a product and the suggestions «Póngale su toque» of
 * a listing. A signed-in seller with a published listing sees the discount of «Detailing antes de las fotos».
 */
@ApplicationScoped
public class CatalogQueryService {

    static final int MAX_SUGGESTIONS = 3;

    @Inject
    CarServiceRepository services;

    @Inject
    ServiceSettingsRepository settingsRepository;

    @Inject
    ServiceDirectory directory;

    @Inject
    VehicleResolver vehicles;

    @Inject
    PartnerAgendaPort agenda;

    @Inject
    GeoPlacePort geo;

    @Inject
    PartsForServicesPort parts;

    @Inject
    SellerListingsPort sellerListings;

    @Inject
    CurrentUser currentUser;

    @Transactional
    public ServiceViews.Listing list(ServiceCategory category, ServiceRequests.VehicleRef vehicleRef, String near) {
        ServiceCategory shown = category == null ? ServiceCategory.DETAILING : category;
        if (!shown.isTab()) {
            throw new InvalidRequestException(CarServiceErrorCodes.SERVICES_INVALID, "category", List.of("category"));
        }
        VehicleResolver.Resolved vehicle = vehicles.resolve(vehicleRef);
        GeoPoint point = point(near);
        ServiceSettings settings = settingsRepository.current();
        BigDecimal sellerPct = sellerDiscount(settings);
        List<ServiceViews.ServiceCard> cards = new ArrayList<>(directory.cards(services.active(shown),
                new ServiceDirectory.Context(vehicle.size(), point, true, sellerPct, false)));
        if (point != null) {
            cards.sort(Comparator.comparing(card -> card.partner().distanceKm() == null ? Double.MAX_VALUE
                    : card.partner().distanceKm().doubleValue()));
        }
        ServiceViews.SellerOffer sellerOffer = null;
        if (sellerPct != null) {
            sellerOffer = directory.cards(services.active(ServiceCategory.DETAILING),
                            new ServiceDirectory.Context(vehicle.size(), point, true, sellerPct, false)).stream()
                    .filter(card -> card.priceForSize() != null)
                    .min(Comparator.comparing(ServiceViews.ServiceCard::priceForSize))
                    .map(card -> new ServiceViews.SellerOffer(sellerPct, card, card.priceForSize(), card.sellerPrice()))
                    .orElse(null);
        }
        return new ServiceViews.Listing(shown.name(), vehicle.view(), counts(), cards, info(settings), sellerOffer);
    }

    @Transactional
    public ServiceViews.ServiceCard detail(UUID id, ServiceRequests.VehicleRef vehicleRef, String near) {
        CarService service = services.findById(id);
        if (service == null || !service.isActive()) {
            throw notFound();
        }
        VehicleResolver.Resolved vehicle = vehicles.resolve(vehicleRef);
        ServiceSettings settings = settingsRepository.current();
        List<ServiceViews.ServiceCard> cards = directory.cards(List.of(service),
                new ServiceDirectory.Context(vehicle.size(), point(near), true, sellerDiscount(settings), false));
        if (cards.isEmpty()) {
            throw notFound();
        }
        return cards.get(0);
    }

    @Transactional
    public ServiceViews.Availability availability(UUID id, LocalDate date) {
        CarService service = services.findById(id);
        if (service == null || !service.isActive()) {
            throw notFound();
        }
        return new ServiceViews.Availability(id, date, agenda.freeSlots(service.getPartnerId(), date,
                        java.time.Duration.ofMinutes(service.getDurationMinutes())).stream()
                .map(slot -> new ServiceViews.Slot(slot.startsAt(), slot.endsAt(), slot.remaining())).toList());
    }

    @Transactional
    public ServiceViews.Info info() {
        return info(settingsRepository.current());
    }

    /** The active mixed packs priced for the vehicle size (services at the price of the size). */
    @Transactional
    public List<ServiceViews.Pack> packs(ServiceRequests.VehicleRef vehicleRef) {
        VehicleResolver.Resolved vehicle = vehicles.resolve(vehicleRef);
        List<ServiceViews.Pack> result = new ArrayList<>();
        for (PartsForServicesPort.Pack pack : parts.activePacks()) {
            result.add(pack(pack, vehicle.size()));
        }
        return result;
    }

    @Transactional
    public ServiceViews.Pack packOne(UUID kitId, ServiceRequests.VehicleRef vehicleRef) {
        PartsForServicesPort.Pack pack = parts.pack(kitId).filter(PartsForServicesPort.Pack::active)
                .orElseThrow(() -> new NotFoundException(CarServiceErrorCodes.SERVICES_PACK_NOT_FOUND,
                        "Pack not found"));
        return pack(pack, vehicles.resolve(vehicleRef).size());
    }

    /** «+ Instalación en <Taller> ₡X»: the workshops that install the category of this product. */
    @Transactional
    public List<ServiceViews.Installation> installations(UUID offerId, ServiceRequests.VehicleRef vehicleRef) {
        PartsForServicesPort.Product product = parts.product(offerId).filter(PartsForServicesPort.Product::active)
                .orElse(null);
        if (product == null || !product.installable()) {
            return List.of();
        }
        VehicleSize size = vehicles.resolve(vehicleRef).size();
        List<CarService> matching = services.active(ServiceCategory.INSTALLATION).stream()
                .filter(service -> service.installs(product.category())).toList();
        return directory.cards(matching, new ServiceDirectory.Context(size, null, true, null, false)).stream()
                .map(card -> new ServiceViews.Installation(card,
                        card.priceForSize() != null ? card.priceForSize() : card.fromPrice(), product.offerId(),
                        product.title()))
                .sorted(Comparator.comparing(ServiceViews.Installation::price,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    /** «Póngale su toque» on a listing: polarizado, PPF and detailing for the size of that car, cheapest first. */
    @Transactional
    public ServiceViews.Suggestions forListing(UUID listingId) {
        VehicleResolver.Resolved vehicle = vehicles.resolve(new ServiceRequests.VehicleRef(null, listingId, null));
        List<CarService> candidates = new ArrayList<>(services.active(ServiceCategory.TINT_PPF));
        candidates.addAll(services.active(ServiceCategory.DETAILING));
        List<ServiceViews.ServiceCard> cards = directory.cards(candidates,
                        ServiceDirectory.Context.of(vehicle.size())).stream()
                .filter(card -> card.priceForSize() != null).toList();
        // One of each category first (variety), then the cheapest.
        List<ServiceViews.ServiceCard> picked = new ArrayList<>();
        for (ServiceCategory category : List.of(ServiceCategory.TINT_PPF, ServiceCategory.DETAILING)) {
            cards.stream().filter(card -> card.category().equals(category.name()))
                    .min(Comparator.comparing(ServiceViews.ServiceCard::priceForSize)).ifPresent(picked::add);
        }
        cards.stream().filter(card -> !picked.contains(card))
                .sorted(Comparator.comparing(ServiceViews.ServiceCard::priceForSize))
                .limit(Math.max(0, MAX_SUGGESTIONS - picked.size())).forEach(picked::add);
        return new ServiceViews.Suggestions(vehicle.view(), picked.stream().limit(MAX_SUGGESTIONS).toList());
    }

    @Transactional
    public ServiceViews.Vehicle vehicle(ServiceRequests.VehicleRef vehicleRef) {
        return vehicles.resolve(vehicleRef).view();
    }

    // ---------- internals ----------

    private ServiceViews.Pack pack(PartsForServicesPort.Pack pack, VehicleSize size) {
        List<ServiceViews.PackProduct> products = new ArrayList<>();
        BigDecimal list = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        boolean available = pack.active();
        for (PartsForServicesPort.PackProduct item : pack.products()) {
            PartsForServicesPort.Product product = item.product();
            BigDecimal line = product.price().multiply(BigDecimal.valueOf(item.quantity()));
            BigDecimal off = PriceBreakdown.of(line, BigDecimal.ZERO, pack.discountPct(), "PACK", BigDecimal.ZERO)
                    .discount();
            boolean ok = product.active() && product.stock() >= item.quantity();
            available &= ok;
            list = list.add(line);
            discount = discount.add(off);
            products.add(new ServiceViews.PackProduct(product.offerId(), product.title(), product.storeName(),
                    product.photoUrl(), item.quantity(), product.price(), line, off, ok));
        }
        Map<UUID, CarService> byId = new java.util.HashMap<>();
        services.byIds(pack.serviceIds()).forEach(service -> byId.put(service.getId(), service));
        List<ServiceViews.PackService> packServices = new ArrayList<>();
        for (UUID serviceId : pack.serviceIds()) {
            CarService service = byId.get(serviceId);
            ServiceViews.ServiceCard card = service == null ? null
                    : directory.card(service, new ServiceDirectory.Context(size, null, true, null, true));
            BigDecimal price = card == null ? null : card.priceForSize();
            boolean ok = card != null && "ACTIVE".equals(card.status()) && price != null
                    && card.nextSlot() != null;
            available &= ok;
            BigDecimal off = price == null ? BigDecimal.ZERO
                    : PriceBreakdown.of(price, BigDecimal.ZERO, pack.discountPct(), "PACK", BigDecimal.ZERO).discount();
            if (price != null) {
                list = list.add(price);
                discount = discount.add(off);
            }
            packServices.add(new ServiceViews.PackService(card, price, off, ok));
        }
        return new ServiceViews.Pack(pack.id(), pack.name(), pack.description(), pack.discountPct(),
                size == null ? null : size.name(), pack.targetBodyTypes(), products, packServices, list, discount,
                list.subtract(discount), available && size != null);
    }

    private Map<ServiceCategory, Long> countMap() {
        Map<ServiceCategory, Long> counts = new EnumMap<>(ServiceCategory.class);
        List<CarService> active = services.allActive();
        Map<UUID, PartnerAgendaPort.PartnerCard> partners = directory.partners(active.stream()
                .map(CarService::getPartnerId).distinct().toList());
        for (CarService service : active) {
            PartnerAgendaPort.PartnerCard partner = partners.get(service.getPartnerId());
            if (partner != null && partner.active() && service.getCategory().isTab()) {
                counts.merge(service.getCategory(), 1L, Long::sum);
            }
        }
        return counts;
    }

    private List<ServiceViews.CategoryCount> counts() {
        Map<ServiceCategory, Long> counts = countMap();
        List<ServiceViews.CategoryCount> result = new ArrayList<>();
        for (ServiceCategory category : ServiceCategory.values()) {
            if (category.isTab()) {
                result.add(new ServiceViews.CategoryCount(category.name(), counts.getOrDefault(category, 0L)));
            }
        }
        return result;
    }

    private BigDecimal sellerDiscount(ServiceSettings settings) {
        Optional<UUID> user = currentUser.optionalId();
        if (user.isEmpty() || settings.getSellerDiscountPct().signum() <= 0
                || !sellerListings.hasPublishedListing(user.get())) {
            return null;
        }
        return settings.getSellerDiscountPct();
    }

    private ServiceViews.Info info(ServiceSettings settings) {
        return new ServiceViews.Info(settings.getTintInfoText(), settings.getTintInfoSource(),
                settings.getQuoteResponseHours(), settings.getSellerDiscountPct());
    }

    private GeoPoint point(String near) {
        if (near == null || !near.matches("[0-9]{3,5}")) {
            return null;
        }
        return geo.find(near).map(GeoPlace::point).orElse(null);
    }

    private static NotFoundException notFound() {
        return new NotFoundException(CarServiceErrorCodes.SERVICES_NOT_FOUND, "Service not found");
    }
}
