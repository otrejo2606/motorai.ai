package ai.motoria.parts.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.TireSize;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.parts.domain.OfferData;
import ai.motoria.parts.domain.OfferStatus;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.PartCategory;
import ai.motoria.parts.domain.ProductCondition;
import ai.motoria.parts.domain.VehicleFit;
import ai.motoria.parts.domain.PartBrand;
import ai.motoria.parts.domain.TireSpec;
import ai.motoria.parts.domain.TireUsage;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.PartBrandRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Products of the stores (add-marketplace-accesorios): the store creates, edits, pauses and reactivates its products
 * (with the rules of their category: allowed condition, attributes, tire size, installation, compatibility with the
 * vehicle catalog, photos) and imports them by CSV (validated row by row, updated by sku); the backoffice moderates (blocks with a note, lifts the
 * block) and sponsors an offer for a period.
 */
@ApplicationScoped
public class OfferService {

    @Inject
    PartOfferRepository offers;

    @Inject
    PartBrandRepository brands;

    @Inject
    PartsStoreRepository stores;

    @Inject
    StoreService storeService;

    @Inject
    PartsSettings settings;

    @Inject
    CategoryService categoryService;

    @Inject
    PhotoService photoService;

    // ---------- store ----------

    @Transactional
    public List<PartsViews.Offer> mine() {
        PartsStore store = storeService.store(storeService.myStoreId());
        Map<UUID, PartBrand> byId = brandsById();
        List<PartOffer> rows = offers.ofStore(store.getId());
        PartsViewMapper.OfferContext context = context(rows);
        return rows.stream().map(offer -> view(offer, byId, store, context)).toList();
    }

    @Transactional
    @Audited
    public PartsViews.Offer create(PartsRequests.SaveOffer request) {
        PartsStore store = storeService.myActiveStore();
        OfferData data = data(request, categoryService.directory(), store.getId());
        requireFreeSku(store.getId(), data.sku(), null);
        PartOffer offer;
        try {
            offer = PartOffer.create(store.getId(), data);
            offer.requirements(request.requiredDrive(), request.bodyTypes(), request.fitNote());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
        offers.persist(offer);
        return view(offer, brandsById(), store, context(List.of(offer)));
    }

    @Transactional
    @Audited
    public PartsViews.Offer update(UUID id, PartsRequests.SaveOffer request) {
        PartsStore store = storeService.myActiveStore();
        PartOffer offer = own(id, store.getId());
        OfferData data = data(request, categoryService.directory(), store.getId());
        if (!offer.getCategory().equals(data.category())) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_OFFER_INVALID, "category", List.of("category"));
        }
        requireFreeSku(store.getId(), data.sku(), id);
        try {
            offer.update(data);
            offer.requirements(request.requiredDrive(), request.bodyTypes(), request.fitNote());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
        return view(offer, brandsById(), store, context(List.of(offer)));
    }

    @Transactional
    @Audited
    public PartsViews.Offer pause(UUID id, boolean paused) {
        PartsStore store = storeService.myActiveStore();
        PartOffer offer = own(id, store.getId());
        try {
            if (paused) {
                offer.pause();
            } else {
                offer.activate();
            }
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartsErrorCodes.PARTS_OFFER_STATE, exception.getMessage());
        }
        return view(offer, brandsById(), store, context(List.of(offer)));
    }

    /** Validates every row; with {@code apply} creates or updates (by sku) the valid ones. */
    @Transactional
    @Audited
    public PartsViews.ImportResult importCsv(PartsRequests.ImportOffers request) {
        PartsStore store = storeService.myActiveStore();
        OfferCsv.Parsed parsed = OfferCsv.parse(request.csv(), settings.importMaxRows());
        if (!parsed.errors().isEmpty()) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_CSV_INVALID, "The CSV header is not valid",
                    parsed.errors());
        }
        Map<String, PartBrand> bySlug = brands.all().stream().filter(PartBrand::isActive)
                .collect(Collectors.toMap(PartBrand::getSlug, Function.identity()));
        CategoryDirectory directory = categoryService.directory();
        List<PartsViews.ImportRow> rows = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        int created = 0;
        int updated = 0;
        int rejected = 0;
        for (OfferCsv.Row row : parsed.rows()) {
            Map<String, String> v = row.values();
            List<String> errors = new ArrayList<>();
            String sku = v.getOrDefault("sku", "").strip();
            if (sku.isEmpty()) {
                errors.add("sku");
            } else if (!seen.add(sku)) {
                errors.add("skuRepeated");
            }
            OfferData data = null;
            OfferCsv.Requirements requirements = null;
            try {
                data = csvData(v, bySlug, directory, errors);
            } catch (IllegalArgumentException exception) {
                errors.add(exception.getMessage());
            }
            try {
                requirements = OfferCsv.requirements(v);
            } catch (IllegalArgumentException exception) {
                errors.add(exception.getMessage());
            }
            Optional<PartOffer> existing = sku.isEmpty() ? Optional.empty() : offers.bySku(store.getId(), sku);
            if (errors.isEmpty() && data != null) {
                try {
                    if (existing.isPresent() && !existing.get().getCategory().equals(data.category())) {
                        throw new IllegalArgumentException("category");
                    }
                    PartOffer offer = existing.orElse(null);
                    if (offer == null) {
                        offer = PartOffer.create(store.getId(), data);
                        requirements.applyTo(offer);
                        if (request.apply()) {
                            offers.persist(offer);
                        }
                        created++;
                        rows.add(new PartsViews.ImportRow(row.line(), sku, "CREATE", List.of()));
                    } else {
                        if (request.apply()) {
                            offer.update(data);
                            requirements.applyTo(offer);
                        } else {
                            requirements.applyTo(PartOffer.create(store.getId(), data));
                        }
                        updated++;
                        rows.add(new PartsViews.ImportRow(row.line(), sku, "UPDATE", List.of()));
                    }
                    continue;
                } catch (IllegalArgumentException exception) {
                    errors.add(exception.getMessage());
                }
            }
            rejected++;
            rows.add(new PartsViews.ImportRow(row.line(), sku, "REJECT", errors));
        }
        Log.infov("parts.offers.import store={0} apply={1} created={2} updated={3} rejected={4}", store.getId(),
                request.apply(), created, updated, rejected);
        return new PartsViews.ImportResult(request.apply(), created, updated, rejected, rows);
    }

    // ---------- backoffice ----------

    @Transactional
    public PageResponse<PartsViews.Offer> search(UUID storeId, OfferStatus status, boolean sponsoredOnly,
                                                 String category, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        Map<UUID, PartBrand> byId = brandsById();
        List<PartOffer> rows = offers.search(storeId, status, sponsoredOnly, category, Math.max(0, page), safeSize);
        Map<UUID, PartsStore> storesById = stores.byIds(rows.stream().map(PartOffer::getStoreId).distinct().toList())
                .stream().collect(Collectors.toMap(PartsStore::getId, Function.identity()));
        PartsViewMapper.OfferContext context = context(rows);
        return new PageResponse<>(rows.stream()
                .map(offer -> view(offer, byId, storesById.get(offer.getStoreId()), context)).toList(), page,
                safeSize, offers.countSearch(storeId, status, sponsoredOnly, category));
    }

    @Transactional
    @Audited
    public PartsViews.Offer block(UUID id, String note) {
        PartOffer offer = offer(id);
        try {
            offer.block(note);
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
        return view(offer, brandsById(), stores.findById(offer.getStoreId()), context(List.of(offer)));
    }

    @Transactional
    @Audited
    public PartsViews.Offer unblock(UUID id) {
        PartOffer offer = offer(id);
        try {
            offer.unblock();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartsErrorCodes.PARTS_OFFER_STATE, exception.getMessage());
        }
        return view(offer, brandsById(), stores.findById(offer.getStoreId()), context(List.of(offer)));
    }

    @Transactional
    @Audited
    public PartsViews.Offer sponsor(UUID id, PartsRequests.Sponsor request) {
        PartOffer offer = offer(id);
        if (request.until().isBefore(settings.today())) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_OFFER_INVALID, "sponsorship");
        }
        try {
            offer.sponsor(request.from(), request.until());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
        return view(offer, brandsById(), stores.findById(offer.getStoreId()), context(List.of(offer)));
    }

    @Transactional
    @Audited
    public PartsViews.Offer endSponsorship(UUID id) {
        PartOffer offer = offer(id);
        offer.endSponsorship();
        return view(offer, brandsById(), stores.findById(offer.getStoreId()), context(List.of(offer)));
    }

    // ---------- internals ----------

    PartOffer offer(UUID id) {
        PartOffer offer = offers.findById(id);
        if (offer == null) {
            throw new NotFoundException(PartsErrorCodes.PARTS_OFFER_NOT_FOUND, "Offer not found");
        }
        return offer;
    }

    private PartOffer own(UUID id, UUID storeId) {
        PartOffer offer = offer(id);
        if (!offer.getStoreId().equals(storeId)) {
            // Never reveal another store's offer.
            throw new NotFoundException(PartsErrorCodes.PARTS_OFFER_NOT_FOUND, "Offer not found");
        }
        return offer;
    }

    private void requireFreeSku(UUID storeId, String sku, UUID self) {
        if (sku == null) {
            return;
        }
        offers.bySku(storeId, sku).filter(other -> !other.getId().equals(self)).ifPresent(other -> {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_OFFER_INVALID, "sku");
        });
    }

    Map<UUID, PartBrand> brandsById() {
        return brands.all().stream().collect(Collectors.toMap(PartBrand::getId, Function.identity()));
    }

    PartsViewMapper.OfferContext context(List<PartOffer> rows) {
        return new PartsViewMapper.OfferContext(categoryService.directory(), categoryService.catalogNames(rows),
                settings.partnerInstallEstimate());
    }

    PartsViews.Offer view(PartOffer offer, Map<UUID, PartBrand> byId, PartsStore store,
                          PartsViewMapper.OfferContext context) {
        return PartsViewMapper.offer(offer, byId.get(offer.getBrandId()), store, context,
                offer.sponsoredOn(settings.today()), false, null, true);
    }

    /** Uploads a product photo of the store (re-encoded as JPEG) and returns its public URL. */
    public String uploadPhoto(PartsRequests.Logo request) {
        PartsStore store = storeService.myActiveStore();
        return photoService.publish(store.getId(), request);
    }

    private static InvalidRequestException invalid(IllegalArgumentException exception) {
        return new InvalidRequestException(PartsErrorCodes.PARTS_OFFER_INVALID, exception.getMessage(),
                List.of(exception.getMessage()));
    }

    private OfferData data(PartsRequests.SaveOffer request, CategoryDirectory directory, UUID storeId) {
        PartBrand brand = brands.findById(request.brandId());
        if (brand == null || !brand.isActive()) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_BRAND_NOT_FOUND, "Brand not found");
        }
        CategoryDirectory.Rules rules = activeRules(directory, request.category());
        TireSpec spec = null;
        if (rules.tireSizing()) {
            if (request.width() == null || request.profile() == null || request.rim() == null
                    || !TireSize.valid(request.width(), request.profile(), request.rim())) {
                throw new InvalidRequestException(PartsErrorCodes.PARTS_SIZE_INVALID, "size", List.of("size"));
            }
            if (request.usage() == null) {
                throw new InvalidRequestException(PartsErrorCodes.PARTS_OFFER_INVALID, "usage", List.of("usage"));
            }
            try {
                spec = TireSpec.of(new TireSize(request.width(), request.profile(), request.rim()),
                        request.loadIndex(), request.speedIndex(), request.usage(), request.dotYear(),
                        settings.today().getYear());
            } catch (IllegalArgumentException exception) {
                throw invalid(exception);
            }
        }
        List<VehicleFit> fits = new ArrayList<>();
        try {
            if (!request.universal() && request.compat() != null) {
                for (PartsRequests.Fit fit : request.compat()) {
                    fits.add(new VehicleFit(fit.make(), fit.model(), fit.from(), fit.to()));
                }
            }
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_COMPAT_INVALID, "compat", List.of("compat"));
        }
        categoryService.requireKnown(fits);
        return checked(rules, new OfferData(rules.code(), request.condition(), brand.getId(), request.line(),
                request.sku(), spec, attributes(rules, request.attributes()), request.universal() || rules.tireSizing(),
                fits, photoService.ownedPhotos(storeId, request.photos()), request.warrantyMonths(), request.price(),
                request.stock(), request.installAtStore(), request.pickup(), request.shipping(), request.installPrice(),
                rules.tireSizing() ? request.alignmentPrice() : null, request.shippingPrice(), request.province(),
                request.canton(), request.description()));
    }

    private static CategoryDirectory.Rules activeRules(CategoryDirectory directory, String code) {
        CategoryDirectory.Rules rules = directory.rules(code).orElse(null);
        if (rules == null || !rules.category().isActive()) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_CATEGORY_NOT_FOUND, "Category not found",
                    List.of("category"));
        }
        return rules;
    }

    private static Map<String, String> attributes(CategoryDirectory.Rules rules, Map<String, String> values) {
        try {
            return PartCategory.checkValues(rules.schema(), values);
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
    }

    /** Rules of the category that the offer itself cannot know: condition and installation. */
    private static OfferData checked(CategoryDirectory.Rules rules, OfferData data) {
        if (data.condition() != null && !rules.conditions().contains(data.condition())) {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_CONDITION_NOT_ALLOWED,
                    "Condition " + data.condition() + " is not allowed in " + rules.code());
        }
        if (data.installAtStore() && !rules.installable()) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_OFFER_INVALID, "installAtStore",
                    List.of("installAtStore"));
        }
        return data;
    }

    /** A row of the CSV as offer data; the field names of the errors are the column names of the offer. */
    private OfferData csvData(Map<String, String> v, Map<String, PartBrand> bySlug, CategoryDirectory directory,
                              List<String> errors) {
        String code = v.getOrDefault("categoria", "").isBlank() ? "llantas"
                : v.get("categoria").strip().toLowerCase(Locale.ROOT);
        CategoryDirectory.Rules rules = directory.rules(code).filter(found -> found.category().isActive())
                .orElse(null);
        if (rules == null) {
            errors.add("category");
            return null;
        }
        PartBrand brand = bySlug.get(PartBrand.slugOf(v.getOrDefault("marca", "")));
        if (brand == null) {
            errors.add("brand");
        }
        ProductCondition condition = condition(v.get("condicion"));
        if (condition == null) {
            errors.add("condition");
        }
        Optional<TireSize> size = Optional.empty();
        TireUsage usage = null;
        if (rules.tireSizing()) {
            if (!v.getOrDefault("medida", "").isBlank()) {
                size = TireSize.parse(v.get("medida"));
            } else {
                Integer width = integer(v.get("ancho"));
                Integer profile = integer(v.get("perfil"));
                Integer rim = integer(v.get("rin"));
                size = width != null && profile != null && rim != null && TireSize.valid(width, profile, rim)
                        ? Optional.of(new TireSize(width, profile, rim)) : Optional.empty();
            }
            if (size.isEmpty()) {
                errors.add("size");
            }
            usage = usage(v.get("uso"));
            if (usage == null) {
                errors.add("usage");
            }
        }
        BigDecimal price = money(v.get("precio"));
        if (price == null) {
            errors.add("price");
        }
        Integer stock = integer(v.get("existencias"));
        if (stock == null) {
            errors.add("stock");
        }
        Boolean install = flag(v, "instalacion", errors);
        Boolean pickup = flag(v, "retiro", errors);
        Boolean shipping = flag(v, "envio", errors);
        Integer load = optionalInteger(v.get("indice_carga"), "loadIndex", errors);
        Integer dot = optionalInteger(v.get("anio_dot"), "dotYear", errors);
        Integer warranty = optionalInteger(v.get("garantia_meses"), "warrantyMonths", errors);
        BigDecimal installPrice = optionalMoney(v.get("precio_instalacion"), "installPrice", errors);
        BigDecimal alignmentPrice = optionalMoney(v.get("precio_alineacion"), "alignmentPrice", errors);
        BigDecimal shippingPrice = optionalMoney(v.get("precio_envio"), "shippingPrice", errors);
        boolean universal = rules.tireSizing() || Boolean.TRUE.equals(OfferCsv.bool(v.get("universal")));
        List<VehicleFit> fits = new ArrayList<>();
        try {
            fits = universal ? List.of() : OfferCsv.fits(v.get("compatible"));
        } catch (IllegalArgumentException exception) {
            errors.add("compat");
        }
        Map<String, String> attributes = Map.of();
        try {
            attributes = PartCategory.checkValues(rules.schema(), OfferCsv.attributes(v.get("atributos")));
        } catch (IllegalArgumentException exception) {
            errors.add(exception.getMessage());
        }
        if (!errors.isEmpty()) {
            return null;
        }
        try {
            categoryService.requireKnown(fits);
        } catch (InvalidRequestException exception) {
            errors.add("compat");
            return null;
        }
        TireSpec spec = rules.tireSizing() ? TireSpec.of(size.get(), load, v.get("indice_velocidad"), usage, dot,
                settings.today().getYear()) : null;
        try {
            return checked(rules, new OfferData(rules.code(), condition, brand.getId(), v.get("linea"), v.get("sku"),
                    spec, attributes, universal, fits, List.of(), warranty, price, stock, install, pickup, shipping,
                    installPrice, rules.tireSizing() ? alignmentPrice : null, shippingPrice, v.get("provincia"),
                    v.get("canton"), v.get("descripcion")));
        } catch (BusinessRuleException | InvalidRequestException exception) {
            errors.add(exception instanceof BusinessRuleException ? "condition" : "installAtStore");
            return null;
        }
    }

    static ProductCondition condition(String value) {
        if (value == null || value.isBlank()) {
            return ProductCondition.NEW;
        }
        String v = Normalizer.normalize(value.strip().toUpperCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return switch (v) {
            case "NEW", "NUEVO", "NUEVA" -> ProductCondition.NEW;
            case "REFURBISHED", "REACONDICIONADO", "REACONDICIONADA" -> ProductCondition.REFURBISHED;
            case "USED", "USADO", "USADA" -> ProductCondition.USED;
            default -> null;
        };
    }

    private static Boolean flag(Map<String, String> v, String column, List<String> errors) {
        Boolean value = OfferCsv.bool(v.get(column));
        if (value == null) {
            errors.add(switch (column) {
                case "instalacion" -> "installAtStore";
                case "retiro" -> "pickup";
                default -> "shipping";
            });
            return false;
        }
        return value;
    }

    static TireUsage usage(String value) {
        if (value == null) {
            return null;
        }
        String v = Normalizer.normalize(value.strip().toUpperCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace("/", "");
        return switch (v) {
            case "HT", "RUTA", "CIUDAD", "RUTA  CIUDAD", "RUTA CIUDAD" -> TireUsage.HT;
            case "AT", "TODO TERRENO", "TODOTERRENO" -> TireUsage.AT;
            case "MT", "LODO" -> TireUsage.MT;
            default -> null;
        };
    }

    private static Integer integer(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(value.strip());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static Integer optionalInteger(String value, String field, List<String> errors) {
        if (value == null || value.isBlank()) {
            return null;
        }
        Integer parsed = integer(value);
        if (parsed == null) {
            errors.add(field);
        }
        return parsed;
    }

    /** Colones: «98500», «98 500», «98.500» or «₡98,500» (no decimals). */
    static BigDecimal money(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String digits = value.replaceAll("[\\s₡.,]", "").replace("CRC", "");
        if (!digits.matches("\\d{1,9}")) {
            return null;
        }
        return new BigDecimal(digits);
    }

    private static BigDecimal optionalMoney(String value, String field, List<String> errors) {
        if (value == null || value.isBlank()) {
            return null;
        }
        BigDecimal parsed = money(value);
        if (parsed == null) {
            errors.add(field);
        }
        return parsed;
    }
}
