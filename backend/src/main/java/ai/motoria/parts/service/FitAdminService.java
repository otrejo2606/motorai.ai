package ai.motoria.parts.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.CarServiceCatalogPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.Roles;
import ai.motoria.parts.domain.OfferStatus;
import ai.motoria.parts.domain.PartBrand;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsKit;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.VehicleFit;
import ai.motoria.parts.domain.WheelSpec;
import ai.motoria.parts.dto.FitRequests;
import ai.motoria.parts.dto.FitViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.repository.PartBrandRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsKitRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.WheelSpecRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Backoffice of «Accesorios para su carro» (add-accesorios-compatibles): the wheel data of each catalog model and years
 * and the kits curated by Motoria. The kit discount is money Motoria gives up from its commission, so only ADMIN sets
 * or changes it (like the commissions); BACKOFFICE assembles kits and turns them on and off.
 */
@ApplicationScoped
public class FitAdminService {

    @Inject
    WheelSpecRepository wheelSpecs;

    @Inject
    PartsKitRepository kits;

    @Inject
    PartOfferRepository offers;

    @Inject
    PartsStoreRepository stores;

    @Inject
    PartBrandRepository brands;

    @Inject
    CategoryService categoryService;

    @Inject
    CurrentUser currentUser;

    /** add-servicios-carro: names the services of the mixed packs (absent in unit tests). */
    @Inject
    Instance<CarServiceCatalogPort> serviceCatalog;

    // ---------- wheel data ----------

    @Transactional
    public List<FitViews.WheelSpec> wheelSpecs() {
        List<WheelSpec> rows = wheelSpecs.all();
        Set<String> codes = new LinkedHashSet<>();
        rows.forEach(row -> {
            codes.add(row.getMake());
            codes.add(row.getModel());
        });
        Map<String, String> names = categoryService.names(codes);
        return rows.stream().map(row -> view(row, names)).toList();
    }

    @Transactional
    @Audited
    public FitViews.WheelSpec createWheelSpec(FitRequests.SaveWheelSpec request) {
        WheelSpec spec;
        try {
            spec = WheelSpec.create(data(request));
        } catch (IllegalArgumentException exception) {
            throw invalidSpec(exception.getMessage());
        }
        requireKnown(spec.getMake(), spec.getModel());
        wheelSpecs.persist(spec);
        return view(spec, categoryService.names(List.of(spec.getMake(), spec.getModel())));
    }

    @Transactional
    @Audited
    public FitViews.WheelSpec updateWheelSpec(UUID id, FitRequests.SaveWheelSpec request) {
        WheelSpec spec = wheelSpecs.findById(id);
        if (spec == null) {
            throw new NotFoundException(PartsErrorCodes.PARTS_WHEEL_SPEC_NOT_FOUND, "Wheel data not found");
        }
        try {
            spec.update(data(request));
        } catch (IllegalArgumentException exception) {
            throw invalidSpec(exception.getMessage());
        }
        requireKnown(spec.getMake(), spec.getModel());
        return view(spec, categoryService.names(List.of(spec.getMake(), spec.getModel())));
    }

    @Transactional
    @Audited
    public void deleteWheelSpec(UUID id) {
        if (!wheelSpecs.deleteById(id)) {
            throw new NotFoundException(PartsErrorCodes.PARTS_WHEEL_SPEC_NOT_FOUND, "Wheel data not found");
        }
    }

    // ---------- kits ----------

    @Transactional
    public List<FitViews.KitAdmin> kits() {
        List<PartsKit> rows = kits.all();
        return views(rows);
    }

    @Transactional
    @Audited
    public FitViews.KitAdmin createKit(FitRequests.SaveKit request) {
        PartsKit.Data data = data(request);
        if (data.discountPct() != null && data.discountPct().signum() > 0) {
            requireAdmin();
        }
        checkKit(data);
        PartsKit kit;
        try {
            kit = PartsKit.create(data);
        } catch (IllegalArgumentException exception) {
            throw invalidKit(exception.getMessage());
        }
        kits.persist(kit);
        return views(List.of(kit)).get(0);
    }

    @Transactional
    @Audited
    public FitViews.KitAdmin updateKit(UUID id, FitRequests.SaveKit request) {
        PartsKit kit = kit(id);
        PartsKit.Data data = data(request);
        BigDecimal requested = data.discountPct() == null ? BigDecimal.ZERO : data.discountPct();
        if (requested.compareTo(kit.getDiscountPct()) != 0) {
            requireAdmin();
        }
        checkKit(data);
        try {
            kit.update(data);
        } catch (IllegalArgumentException exception) {
            throw invalidKit(exception.getMessage());
        }
        return views(List.of(kit)).get(0);
    }

    @Transactional
    @Audited
    public void deleteKit(UUID id) {
        kits.delete(kit(id));
    }

    // ---------- internals ----------

    private PartsKit kit(UUID id) {
        PartsKit kit = kits.findById(id);
        if (kit == null) {
            throw new NotFoundException(PartsErrorCodes.PARTS_KIT_NOT_FOUND, "Kit not found");
        }
        return kit;
    }

    private void requireAdmin() {
        if (!currentUser.hasRole(Roles.ADMIN)) {
            throw new ForbiddenOperationException(PartsErrorCodes.PARTS_KIT_DISCOUNT_ADMIN_ONLY,
                    "Only an administrator sets the discount of a kit");
        }
    }

    /** Every offer exists (any status: a paused one only hides the kit) and the target is in the catalog. */
    private void checkKit(PartsKit.Data data) {
        for (PartsKit.Item item : data.items()) {
            if (item == null || item.offerId() == null || offers.findById(item.offerId()) == null) {
                throw new NotFoundException(PartsErrorCodes.PARTS_OFFER_NOT_FOUND, "Offer not found");
            }
        }
        if (data.services() != null && !data.services().isEmpty()) {
            // add-servicios-carro: a mixed pack only names services that exist (any status: a paused one hides it).
            List<UUID> ids = data.services().stream().filter(java.util.Objects::nonNull)
                    .map(PartsKit.ServiceItem::serviceId).toList();
            Map<UUID, String> known = describeServices(ids);
            if (ids.size() != data.services().size() || !known.keySet().containsAll(ids)) {
                throw invalidKit("services");
            }
        }
        if (data.targetMake() != null && !data.targetMake().isBlank()) {
            try {
                VehicleFit fit = new VehicleFit(data.targetMake(), data.targetModel(), null, null);
                categoryService.requireKnown(List.of(fit));
            } catch (IllegalArgumentException exception) {
                throw invalidKit("target");
            }
        }
    }

    private void requireKnown(String make, String model) {
        try {
            categoryService.requireKnown(List.of(new VehicleFit(make, model, null, null)));
        } catch (InvalidRequestException exception) {
            throw invalidSpec("model");
        }
    }

    private List<FitViews.KitAdmin> views(List<PartsKit> rows) {
        Set<UUID> ids = new LinkedHashSet<>();
        rows.forEach(kit -> kit.getItems().forEach(item -> ids.add(item.offerId())));
        Map<UUID, PartOffer> byId = new java.util.HashMap<>();
        for (UUID id : ids) {
            PartOffer offer = offers.findById(id);
            if (offer != null) {
                byId.put(id, offer);
            }
        }
        Map<UUID, PartsStore> storeById = stores.byIds(byId.values().stream().map(PartOffer::getStoreId).distinct()
                .toList()).stream().collect(Collectors.toMap(PartsStore::getId, Function.identity()));
        Map<UUID, PartBrand> brandById = brands.all().stream()
                .collect(Collectors.toMap(PartBrand::getId, Function.identity()));
        Set<UUID> serviceIds = new LinkedHashSet<>();
        rows.forEach(kit -> kit.getServices().forEach(item -> serviceIds.add(item.serviceId())));
        Map<UUID, String> serviceTitles = serviceIds.isEmpty() ? Map.of() : describeServices(serviceIds);
        List<FitViews.KitAdmin> views = new ArrayList<>();
        for (PartsKit kit : rows) {
            List<FitViews.KitItem> items = new ArrayList<>();
            BigDecimal list = BigDecimal.ZERO;
            BigDecimal discount = BigDecimal.ZERO;
            boolean available = kit.isActive();
            for (PartsKit.Item item : kit.getItems()) {
                PartOffer offer = byId.get(item.offerId());
                PartsStore store = offer == null ? null : storeById.get(offer.getStoreId());
                boolean ok = offer != null && offer.getStatus() == OfferStatus.ACTIVE
                        && offer.getStock() >= item.quantity() && store != null && store.isActive();
                available &= ok;
                if (offer != null) {
                    BigDecimal line = offer.getPrice().multiply(BigDecimal.valueOf(item.quantity()));
                    list = list.add(line);
                    discount = discount.add(kit.discountOf(line));
                }
                PartBrand brand = offer == null ? null : brandById.get(offer.getBrandId());
                items.add(new FitViews.KitItem(item.offerId(), item.quantity(),
                        offer == null ? null : offer.title(brand == null ? null : brand.getName()),
                        offer == null ? null : offer.getStoreId(), store == null ? null : store.getName(),
                        offer == null ? null : offer.getPrice(), offer == null ? null : offer.getStatus().name(),
                        offer == null ? 0 : offer.getStock(), ok));
            }
            views.add(new FitViews.KitAdmin(kit.getId(), kit.getName(), kit.getDescription(), kit.getDiscountPct(),
                    kit.isActive(), kit.getTargetDrive(), kit.getTargetBodyTypes(), kit.getTargetMake(),
                    kit.getTargetModel(), kit.getYearFrom(), kit.getYearTo(), kit.getSortOrder(), items, list,
                    discount, available, kit.getServices().stream().map(item -> new FitViews.KitService(
                            item.serviceId(), serviceTitles.get(item.serviceId()))).toList()));
        }
        return views;
    }

    private Map<UUID, String> describeServices(java.util.Collection<UUID> ids) {
        return serviceCatalog == null || !serviceCatalog.isResolvable() ? Map.of() : serviceCatalog.get().describe(ids);
    }

    private static FitViews.WheelSpec view(WheelSpec spec, Map<String, String> names) {
        return new FitViews.WheelSpec(spec.getId(), spec.getMake(), names.getOrDefault(spec.getMake(), spec.getMake()),
                spec.getModel(), names.getOrDefault(spec.getModel(), spec.getModel()), spec.getYearFrom(),
                spec.getYearTo(), spec.boltPattern().code(), spec.getCenterBoreMm(), spec.getOffsetMin(),
                spec.getOffsetMax(), spec.getDrivetrain(), spec.getBodyType(), spec.getTireSize());
    }

    private static WheelSpec.Data data(FitRequests.SaveWheelSpec r) {
        return new WheelSpec.Data(r.make(), r.model(), r.yearFrom(), r.yearTo(), r.boltPattern(), r.centerBoreMm(),
                r.offsetMin(), r.offsetMax(), r.drivetrain(), r.bodyType(), r.tireSize());
    }

    private static PartsKit.Data data(FitRequests.SaveKit r) {
        List<PartsKit.Item> items = r.items() == null ? List.of() : r.items().stream()
                .map(item -> item == null ? null : new PartsKit.Item(item.offerId(), item.quantity()))
                .toList();
        List<PartsKit.ServiceItem> services = r.services() == null ? List.of() : r.services().stream()
                .map(id -> id == null ? null : new PartsKit.ServiceItem(id)).toList();
        return new PartsKit.Data(r.name(), r.description(), r.discountPct(), r.active(), r.targetDrive(),
                r.targetBodyTypes(), r.targetMake(), r.targetModel(), r.yearFrom(), r.yearTo(), items,
                r.sortOrder(), services);
    }

    private static InvalidRequestException invalidSpec(String field) {
        return new InvalidRequestException(PartsErrorCodes.PARTS_WHEEL_SPEC_INVALID, field, List.of(field));
    }

    private static InvalidRequestException invalidKit(String field) {
        return new InvalidRequestException(PartsErrorCodes.PARTS_KIT_INVALID, field, List.of(field));
    }
}
