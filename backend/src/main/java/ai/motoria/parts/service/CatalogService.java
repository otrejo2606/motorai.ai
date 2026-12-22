package ai.motoria.parts.service;

import ai.motoria.common.domain.TireSize;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.TiveDefectSignalPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.parts.domain.AttributeDef;
import ai.motoria.parts.domain.OfferPricing;
import ai.motoria.parts.domain.OfferStatus;
import ai.motoria.parts.domain.PartBrand;
import ai.motoria.parts.domain.PartCategory;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.repository.PartBrandRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsOrderRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.TireFitmentRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What the buyer sees (add-marketplace-accesorios): the front page (categories with counts, featured products,
 * brands), the search of a category (or of every category by text) with filters, counts per filter value, the tire
 * size for tires, «Compatible con su carro» for a car of «Mi Garaje» or of a listing, one sponsored product at the top,
 * and the context of the buyer (cars with their size and the TIVE warnings mapped to categories).
 *
 * <p>The active products of a category are few (tens to a few thousand), so they are filtered and counted in memory.
 */
@ApplicationScoped
public class CatalogService {

    static final int FEATURED = 8;

    @Inject
    PartOfferRepository offers;

    @Inject
    PartBrandRepository brands;

    @Inject
    PartsStoreRepository stores;

    @Inject
    PartsOrderRepository orders;

    @Inject
    TireFitmentRepository fitments;

    @Inject
    GarageVehiclesPort garage;

    @Inject
    TiveDefectSignalPort tive;

    @Inject
    ListingMarketPort listingMarket;

    @Inject
    CategoryService categoryService;

    @Inject
    CurrentUser currentUser;

    @Inject
    PartsSettings settings;

    /** A car the search is about: from «Mi Garaje» or from a listing. */
    record Car(String title, String make, String model, Integer year) {
    }

    @Transactional
    public PartsViews.SizeOptions sizes() {
        TreeSet<Integer> widths = new TreeSet<>();
        TreeSet<Integer> profiles = new TreeSet<>();
        TreeSet<Integer> rims = new TreeSet<>();
        TreeSet<String> sizes = new TreeSet<>();
        for (Object[] row : offers.activeSizes()) {
            if (row[0] == null || row[1] == null || row[2] == null) {
                continue;
            }
            int width = ((Number) row[0]).intValue();
            int profile = ((Number) row[1]).intValue();
            int rim = ((Number) row[2]).intValue();
            widths.add(width);
            profiles.add(profile);
            rims.add(rim);
            sizes.add(new TireSize(width, profile, rim).code());
        }
        return new PartsViews.SizeOptions(List.copyOf(widths), List.copyOf(profiles), List.copyOf(rims),
                List.copyOf(sizes));
    }

    @Transactional
    public PartsViews.Home home() {
        LocalDate today = settings.today();
        CategoryDirectory directory = categoryService.directory();
        List<PartOffer> all = visible(offers.allActive(), directory, brandsById());
        List<PartOffer> featured = all.stream().filter(offer -> offer.sponsoredOn(today))
                .sorted(Comparator.comparing((PartOffer offer) -> rotation(offer, today))).limit(FEATURED).toList();
        if (featured.size() < FEATURED) {
            Map<UUID, Long> sold = sold();
            List<PartOffer> more = all.stream().filter(offer -> !featured.contains(offer))
                    .sorted(Comparator.comparing((PartOffer offer) -> -sold.getOrDefault(offer.getId(), 0L))
                            .thenComparing(PartOffer::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                            .thenComparing(PartOffer::getId))
                    .filter(distinctCategories()).limit(FEATURED - featured.size()).toList();
            List<PartOffer> merged = new ArrayList<>(featured);
            merged.addAll(more);
            return home(directory, merged, all.size(), today);
        }
        return home(directory, featured, all.size(), today);
    }

    private PartsViews.Home home(CategoryDirectory directory, List<PartOffer> featured, long total, LocalDate today) {
        Map<UUID, PartBrand> brandById = brandsById();
        Map<UUID, PartsStore> storeById = storesOf(featured);
        PartsViewMapper.OfferContext context = context(directory, featured);
        List<PartsViews.Offer> views = featured.stream().map(offer -> PartsViewMapper.offer(offer,
                brandById.get(offer.getBrandId()), storeById.get(offer.getStoreId()), context,
                offer.sponsoredOn(today), false, null, false)).toList();
        List<PartsViews.Brand> brandViews = brandById.values().stream().filter(PartBrand::isActive)
                .sorted(Comparator.comparing(PartBrand::getSortOrder).thenComparing(PartBrand::getName))
                .map(PartsViewMapper::brand).toList();
        return new PartsViews.Home(categoryService.listPublic(), views, brandViews, total);
    }

    private static java.util.function.Predicate<PartOffer> distinctCategories() {
        Set<String> seen = new java.util.HashSet<>();
        return offer -> seen.add(offer.getCategory());
    }

    /** Daily rotation of the sponsored products so none is always first. */
    private static int rotation(PartOffer offer, LocalDate today) {
        return Math.floorMod(offer.getId().hashCode() + today.getDayOfYear() * 7919, 100_003);
    }

    @Transactional
    public PartsViews.Search search(ProductQuery query) {
        LocalDate today = settings.today();
        CategoryDirectory directory = categoryService.directory();
        Map<UUID, PartBrand> brandById = brandsById();
        CategoryDirectory.Rules rules = query.category() == null ? null : directory.rules(query.category())
                .filter(found -> found.category().isActive()).orElseThrow(() -> new NotFoundException(
                        PartsErrorCodes.PARTS_CATEGORY_NOT_FOUND, "Category not found"));
        List<PartOffer> source;
        if (rules != null && rules.tireSizing() && query.size() != null) {
            source = offers.activeTires(query.size());
        } else if (rules != null) {
            source = offers.active(directory.withChildren(rules.code()));
        } else {
            source = offers.allActive();
        }
        List<PartOffer> all = visible(source, directory, brandById).stream()
                .filter(offer -> query.size() == null || offer.getTire() != null
                        && offer.getTire().size().equals(query.size()))
                .filter(offer -> query.text() == null || matchesText(offer, query.text(), brandById, directory))
                .toList();
        Car car = car(query);
        Map<UUID, PartsStore> storeById = storesOf(all);
        BigDecimal estimate = settings.partnerInstallEstimate();
        List<AttributeDef> filterable = rules == null ? List.of()
                : rules.schema().stream().filter(AttributeDef::filterable).toList();

        Filter filter = new Filter(query, car, brandById, directory);
        List<PartOffer> matching = all.stream().filter(offer -> filter.matches(offer, null, null)).toList();
        Map<String, List<PartsViews.Facet>> attributeFacets = new LinkedHashMap<>();
        for (AttributeDef def : filterable) {
            attributeFacets.put(def.key(), filter.facet(all, ProductQuery.Facet.ATTRIBUTE, def.key()));
        }
        PartsViews.Facets facets = new PartsViews.Facets(filter.facet(all, ProductQuery.Facet.CATEGORY, null),
                filter.facet(all, ProductQuery.Facet.BRAND, null), filter.facet(all, ProductQuery.Facet.CONDITION, null),
                filter.facet(all, ProductQuery.Facet.USAGE, null), filter.facet(all, ProductQuery.Facet.DELIVERY, null),
                filter.facet(all, ProductQuery.Facet.PROVINCE, null), filter.facet(all, ProductQuery.Facet.WARRANTY, null),
                car == null ? List.of() : filter.facet(all, ProductQuery.Facet.COMPAT, null), attributeFacets);

        List<PartOffer> sponsoredCandidates = matching.stream().filter(offer -> offer.sponsoredOn(today))
                .sorted(Comparator.comparing(PartOffer::getId)).toList();
        PartOffer sponsored = sponsoredCandidates.isEmpty() ? null
                : sponsoredCandidates.get(today.getDayOfYear() % sponsoredCandidates.size());

        boolean tires = rules != null && rules.tireSizing();
        ProductQuery.Sort sort = query.sort() == ProductQuery.Sort.RELEVANCE && tires ? ProductQuery.Sort.SET_PRICE
                : query.sort();
        Comparator<PartOffer> byFit = Comparator.comparing((PartOffer offer) -> car != null
                && fits(offer, car) ? 0 : 1);
        Comparator<PartOffer> order = switch (sort) {
            case PRICE, RELEVANCE -> Comparator.comparing(PartOffer::getPrice);
            case PRICE_DESC -> Comparator.comparing(PartOffer::getPrice).reversed();
            case DOT_YEAR -> Comparator.comparing((PartOffer offer) -> offer.getTire() == null
                    || offer.getTire().getDotYear() == null ? 0 : offer.getTire().getDotYear()).reversed();
            case NEWEST -> Comparator.comparing(PartOffer::getCreatedAt,
                    Comparator.nullsLast(Comparator.reverseOrder()));
            case SET_PRICE -> Comparator.comparing(offer -> offer.getTire() == null ? offer.getPrice()
                    : OfferPricing.installedSet(offer, estimate).amount());
        };
        if (sort == ProductQuery.Sort.RELEVANCE) {
            order = byFit.thenComparing(order);
        }
        List<PartOffer> organic = matching.stream().filter(offer -> offer != sponsored)
                .sorted(order.thenComparing(PartOffer::getPrice).thenComparing(PartOffer::getId)).toList();

        Map<UUID, Long> sold = sold();
        UUID bestSeller = matching.stream().filter(offer -> sold.getOrDefault(offer.getId(), 0L) >= 2)
                .max(Comparator.comparing((PartOffer offer) -> sold.get(offer.getId())).thenComparing(PartOffer::getId))
                .map(PartOffer::getId).orElse(null);

        int from = Math.min(query.page() * query.pageSize(), organic.size());
        int to = Math.min(from + query.pageSize(), organic.size());
        List<PartOffer> page = organic.subList(from, to);
        List<PartOffer> shown = new ArrayList<>(page);
        if (sponsored != null) {
            shown.add(sponsored);
        }
        PartsViewMapper.OfferContext context = context(directory, shown);
        List<PartsViews.Offer> items = page.stream()
                .map(offer -> PartsViewMapper.offer(offer, brandById.get(offer.getBrandId()),
                        storeById.get(offer.getStoreId()), context, false, offer.getId().equals(bestSeller),
                        car == null ? null : fits(offer, car), false))
                .toList();
        PartsViews.Offer sponsoredView = sponsored == null || query.page() > 0 ? null
                : PartsViewMapper.offer(sponsored, brandById.get(sponsored.getBrandId()),
                storeById.get(sponsored.getStoreId()), context, true, sponsored.getId().equals(bestSeller),
                car == null ? null : fits(sponsored, car), false);
        BigDecimal min = all.stream().map(PartOffer::getPrice).min(BigDecimal::compareTo).orElse(null);
        BigDecimal max = all.stream().map(PartOffer::getPrice).max(BigDecimal::compareTo).orElse(null);
        return new PartsViews.Search(rules == null ? null : rules.code(),
                query.size() == null ? null : query.size().code(), query.size() == null ? null : query.size().label(),
                car == null ? null : car.title(), matching.size(), query.page(), query.pageSize(), sponsoredView,
                items, facets, min, max, estimate);
    }

    @Transactional
    public PartsViews.Offer offer(UUID id, UUID carId) {
        PartOffer offer = offers.findById(id);
        PartsStore store = offer == null ? null : stores.findById(offer.getStoreId());
        if (offer == null || offer.getStatus() != OfferStatus.ACTIVE || store == null || !store.isActive()) {
            throw new NotFoundException(PartsErrorCodes.PARTS_OFFER_NOT_FOUND, "Offer not found");
        }
        PartBrand brand = offer.getBrandId() == null ? null : brands.findById(offer.getBrandId());
        Car car = carId == null ? null : garageCar(carId).orElse(null);
        return PartsViewMapper.offer(offer, brand, store, context(categoryService.directory(), List.of(offer)),
                offer.sponsoredOn(settings.today()), false, car == null ? null : fits(offer, car), false);
    }

    /**
     * Context of the buyer: their cars of «Mi Garaje» (signed in) with tire size and TIVE warnings by category and,
     * when they come from a listing, its suggested size and warnings.
     */
    @Transactional
    public PartsViews.Context context(UUID listingId) {
        CategoryDirectory directory = categoryService.directory();
        List<PartsViews.GarageCar> cars = new ArrayList<>();
        Optional<UUID> user = currentUser.optionalId();
        if (user.isPresent()) {
            for (GarageVehiclesPort.GarageVehicle car : garage.carsOf(user.get())) {
                String suggested = car.tireSize() != null ? null
                        : fitments.sizeFor(car.brand(), car.model(), car.modelYear()).orElse(null);
                cars.add(new PartsViews.GarageCar(car.id(), car.title(), car.makeCode(), car.modelCode(),
                        car.modelYear(), car.tireSize(), suggested,
                        tive.forPlate(car.plateKey()).map(signal -> alerts(signal, directory)).orElse(List.of())));
            }
        }
        PartsViews.ListingFit listing = null;
        if (listingId != null) {
            Optional<MarketListing> found = listingMarket.findListing(listingId)
                    .filter(value -> MarketListing.PUBLISHED.equals(value.status()));
            if (found.isPresent()) {
                MarketListing value = found.get();
                String model = value.catalogModelCode();
                String make = model != null && model.contains(".") ? model.substring(0, model.indexOf('.')) : null;
                listing = new PartsViews.ListingFit(listingId, value.title(), make, model, value.modelYear(),
                        fitments.sizeFor(value.brand(), value.model(), value.modelYear()).orElse(null),
                        tive.forListing(listingId).map(signal -> alerts(signal, directory)).orElse(List.of()));
            }
        }
        return new PartsViews.Context(cars, listing);
    }

    /** The defects of a card grouped by the active top-level category they belong to (tires, brakes, lights…). */
    static List<PartsViews.Alert> alerts(TiveDefectSignalPort.DefectSignal signal, CategoryDirectory directory) {
        List<PartsViews.Alert> alerts = new ArrayList<>();
        for (PartCategory category : directory.all()) {
            if (!category.isActive() || category.getParentCode() != null || category.getTiveMatch() == null) {
                continue;
            }
            List<PartsViews.Defect> defects = signal.defects().stream()
                    .filter(defect -> category.matchesDefect(defect.code(), defect.group(), defect.description()))
                    .map(defect -> new PartsViews.Defect(defect.code(), defect.group(), defect.description(),
                            defect.rating()))
                    .toList();
            if (!defects.isEmpty()) {
                alerts.add(new PartsViews.Alert(category.getCode(), category.getNameEs(), signal.listingId(),
                        signal.inspectionDate(), defects));
            }
        }
        return alerts;
    }

    // ---------- internals ----------

    private Car car(ProductQuery query) {
        if (query.carId() != null) {
            return garageCar(query.carId()).orElse(null);
        }
        if (query.make() != null) {
            return new Car(null, query.make().toUpperCase(Locale.ROOT),
                    query.model() == null ? null : query.model().toUpperCase(Locale.ROOT), query.year());
        }
        return null;
    }

    /** A car of the signed-in buyer's «Mi Garaje» (never another person's). */
    private Optional<Car> garageCar(UUID carId) {
        return currentUser.optionalId().flatMap(user -> garage.carsOf(user).stream()
                .filter(car -> car.id().equals(carId)).findFirst())
                .map(car -> new Car(car.title(), car.makeCode(), car.modelCode(), car.modelYear()));
    }

    static boolean fits(PartOffer offer, Car car) {
        return offer.getTire() != null || offer.fits(car.make(), car.model(), car.year());
    }

    private Map<UUID, PartBrand> brandsById() {
        return brands.all().stream().collect(Collectors.toMap(PartBrand::getId, Function.identity()));
    }

    private Map<UUID, PartsStore> storesOf(List<PartOffer> rows) {
        return stores.byIds(rows.stream().map(PartOffer::getStoreId).distinct().toList()).stream()
                .collect(Collectors.toMap(PartsStore::getId, Function.identity()));
    }

    private PartsViewMapper.OfferContext context(CategoryDirectory directory, List<PartOffer> rows) {
        return new PartsViewMapper.OfferContext(directory, categoryService.catalogNames(rows),
                settings.partnerInstallEstimate());
    }

    private Map<UUID, Long> sold() {
        return orders.soldSince(Instant.now().minus(Duration.ofDays(settings.bestSellerDays())));
    }

    /** Products of active brands and active categories only. */
    static List<PartOffer> visible(List<PartOffer> rows, CategoryDirectory directory, Map<UUID, PartBrand> brandById) {
        return rows.stream().filter(offer -> {
            PartBrand brand = brandById.get(offer.getBrandId());
            return (brand == null || brand.isActive()) && directory.category(offer.getCategory())
                    .map(PartCategory::isActive).orElse(false);
        }).toList();
    }

    static String fold(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** Every word of the text appears in the brand, line, category, size, description or attribute values. */
    static boolean matchesText(PartOffer offer, String text, Map<UUID, PartBrand> brandById,
                               CategoryDirectory directory) {
        PartBrand brand = brandById.get(offer.getBrandId());
        StringBuilder haystack = new StringBuilder();
        haystack.append(brand == null ? "" : brand.getName()).append(' ').append(offer.getLine()).append(' ')
                .append(directory.name(offer.getCategory(), false)).append(' ')
                .append(directory.name(offer.getCategory(), true)).append(' ')
                .append(offer.getDescription() == null ? "" : offer.getDescription()).append(' ')
                .append(String.join(" ", offer.getAttributes().values()));
        if (offer.getTire() != null) {
            haystack.append(' ').append(offer.getTire().size().code()).append(' ')
                    .append(offer.getTire().size().label());
        }
        String folded = fold(haystack.toString().replace('_', ' '));
        for (String word : fold(text).split("\\s+")) {
            if (!word.isBlank() && !folded.contains(word)) {
                return false;
            }
        }
        return true;
    }

    static List<String> deliveries(PartOffer offer) {
        List<String> values = new ArrayList<>();
        if (offer.isInstallAtStore()) {
            values.add("INSTALL");
        }
        if (offer.isPickup()) {
            values.add("PICKUP");
        }
        if (offer.isShipping()) {
            values.add("SHIPPING");
        }
        return values;
    }

    /** The filters of a query with the car resolved. */
    static final class Filter {

        private final ProductQuery query;
        private final Car car;
        private final Map<UUID, PartBrand> brandById;
        private final CategoryDirectory directory;

        Filter(ProductQuery query, Car car, Map<UUID, PartBrand> brandById, CategoryDirectory directory) {
            this.query = query;
            this.car = car;
            this.brandById = brandById;
            this.directory = directory;
        }

        boolean matches(PartOffer offer, ProductQuery.Facet skip, String skipKey) {
            if (skip != ProductQuery.Facet.BRAND && !query.brands().isEmpty()) {
                PartBrand brand = brandById.get(offer.getBrandId());
                if (brand == null || !query.brands().contains(brand.getSlug())) {
                    return false;
                }
            }
            if (skip != ProductQuery.Facet.CONDITION && !query.conditions().isEmpty()
                    && !query.conditions().contains(offer.getCondition().name())) {
                return false;
            }
            if (skip != ProductQuery.Facet.USAGE && !query.usages().isEmpty() && (offer.getTire() == null
                    || !query.usages().contains(offer.getTire().getUsage().name()))) {
                return false;
            }
            if (skip != ProductQuery.Facet.DELIVERY && !query.deliveries().isEmpty()
                    && deliveries(offer).stream().noneMatch(query.deliveries()::contains)) {
                return false;
            }
            if (skip != ProductQuery.Facet.PROVINCE && !query.provinces().isEmpty()
                    && !query.provinces().contains(offer.getProvince())) {
                return false;
            }
            if (skip != ProductQuery.Facet.WARRANTY && query.warranty() && !offer.hasWarranty()) {
                return false;
            }
            if (skip != ProductQuery.Facet.COMPAT && query.compatibleOnly() && car != null && !fits(offer, car)) {
                return false;
            }
            for (Map.Entry<String, Set<String>> entry : query.attributes().entrySet()) {
                if (skip == ProductQuery.Facet.ATTRIBUTE && entry.getKey().equals(skipKey)
                        || entry.getValue().isEmpty()) {
                    continue;
                }
                if (!entry.getValue().contains(offer.getAttributes().get(entry.getKey()))) {
                    return false;
                }
            }
            if (query.priceMin() != null && offer.getPrice().compareTo(query.priceMin()) < 0) {
                return false;
            }
            return query.priceMax() == null || offer.getPrice().compareTo(query.priceMax()) <= 0;
        }

        /** Count of each value with every other filter applied (the values of the same filter are alternatives). */
        List<PartsViews.Facet> facet(List<PartOffer> all, ProductQuery.Facet facet, String key) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (PartOffer offer : all) {
                if (!matches(offer, facet, key)) {
                    continue;
                }
                List<String> values = switch (facet) {
                    case CATEGORY -> List.of(directory.root(offer.getCategory()));
                    case BRAND -> {
                        PartBrand brand = brandById.get(offer.getBrandId());
                        yield brand == null ? List.of() : List.of(brand.getSlug());
                    }
                    case CONDITION -> List.of(offer.getCondition().name());
                    case USAGE -> offer.getTire() == null ? List.of() : List.of(offer.getTire().getUsage().name());
                    case DELIVERY -> deliveries(offer);
                    case PROVINCE -> List.of(offer.getProvince());
                    case WARRANTY -> offer.hasWarranty() ? List.of("DECLARED") : List.of();
                    case COMPAT -> car == null || !fits(offer, car) ? List.of()
                            : offer.isUniversal() || offer.getTire() != null ? List.of("COMPATIBLE", "UNIVERSAL")
                            : List.of("COMPATIBLE");
                    case ATTRIBUTE -> offer.getAttributes().containsKey(key) ? List.of(offer.getAttributes().get(key))
                            : List.of();
                };
                values.forEach(value -> counts.merge(value, 1, Integer::sum));
            }
            return counts.entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                            .thenComparing(Map.Entry.comparingByKey()))
                    .map(entry -> new PartsViews.Facet(entry.getKey(), entry.getValue())).toList();
        }
    }
}
