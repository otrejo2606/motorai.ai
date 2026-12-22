package ai.motoria.parts.service;

import ai.motoria.common.domain.TireSize;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.parts.domain.DriveRequirement;
import ai.motoria.parts.domain.FitStatus;
import ai.motoria.parts.domain.PartBrand;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsKit;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.WheelSpec;
import ai.motoria.parts.dto.FitViews;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.repository.PartBrandRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsKitRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.TireFitmentRepository;
import ai.motoria.parts.repository.WheelSpecRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * «Accesorios para su carro» (add-accesorios-compatibles): the fitting profile of a vehicle (a car of the buyer's «Mi
 * Garaje», a published listing or make/model/year written by hand), the active products grouped in sections with the
 * verdict of {@link CompatibilityEngine} for each one, and the kits curated by Motoria that fit it, priced live.
 */
@ApplicationScoped
public class VehicleFitService {

    public static final int DEFAULT_SIZE = 8;
    public static final int MAX_SIZE = 24;
    static final int MAX_NO_FIT = 4;
    static final int MAX_KITS = 3;
    static final String OTHERS = "otros";

    /** Sections of the page and the top-level categories each one groups; any other category goes to «otros». */
    static final Map<String, List<String>> SECTIONS = sections();

    /** Unknown verdicts not worth listing: the product is not aimed at this vehicle or the vehicle lacks the size. */
    private static final Set<String> HIDDEN_UNKNOWN = Set.of("NOT_DECLARED", "TIRE_SIZE_UNKNOWN",
            "BOLT_PATTERN_UNKNOWN");
    /** No-fit reasons of a wheel that teach the buyer what to look for («su carro usa 6×139,7»). */
    private static final Set<String> USEFUL_NO_FIT = Set.of("BOLT_PATTERN", "CENTER_BORE_SMALL");

    @Inject
    PartOfferRepository offers;

    @Inject
    PartBrandRepository brands;

    @Inject
    PartsStoreRepository stores;

    @Inject
    PartsKitRepository kits;

    @Inject
    WheelSpecRepository wheelSpecs;

    @Inject
    TireFitmentRepository fitments;

    @Inject
    GarageVehiclesPort garage;

    @Inject
    ListingMarketPort listingMarket;

    @Inject
    CategoryService categoryService;

    @Inject
    CurrentUser currentUser;

    @Inject
    PartsSettings settings;

    /** A vehicle as asked for, before the profile is resolved. */
    public record Manual(String make, String model, Integer year, String drivetrain, String bodyType,
                         String tireSize) {
    }

    /** What the page asks: one section (with its page) or every section with its first items. */
    public record Paging(String section, int page, int size) {

        public Paging {
            section = section == null || section.isBlank() ? null : section.strip().toLowerCase(Locale.ROOT);
            page = Math.max(0, Math.min(page, 100));
            size = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        }
    }

    /** The resolved vehicle: what the engine compares with and what the buyer sees. */
    record Resolved(FitViews.Profile profile, CompatibilityEngine.Vehicle vehicle) {
    }

    // ---------- entry points ----------

    /** A car of the signed-in buyer's «Mi Garaje»; another person's car is «not found» (never revealed). */
    @Transactional
    public FitViews.ForVehicle forGarageCar(UUID carId, String drivetrain, String bodyType, Paging paging) {
        UUID user = currentUser.id();
        GarageVehiclesPort.GarageVehicle car = garage.carsOf(user).stream().filter(one -> one.id().equals(carId))
                .findFirst().orElseThrow(VehicleFitService::vehicleNotFound);
        String make = car.makeCode() != null ? car.makeCode() : makeCode(car.brand());
        String model = car.modelCode() != null ? car.modelCode() : modelCode(make, car.model());
        return forVehicle(resolve("GARAGE", make, model, car.brand(), car.model(), car.modelYear(),
                drivetrain(drivetrain), "MANUAL", body(bodyType), "MANUAL", size(car.tireSize()), "GARAGE", null),
                paging);
    }

    /** A published listing (public); drafts, listings in review, paused or sold are «not found». */
    @Transactional
    public FitViews.ForVehicle forListing(UUID listingId, Paging paging) {
        return forVehicle(listing(listingId), paging);
    }

    /** Make, model and year written by hand (public). */
    @Transactional
    public FitViews.ForVehicle forManual(Manual manual, Paging paging) {
        if (manual.make() == null || manual.make().isBlank() || manual.make().length() > 120
                || manual.model() != null && manual.model().length() > 160
                || manual.year() != null && (manual.year() < 1950 || manual.year() > 2100)) {
            throw invalid("vehicle");
        }
        String make = manual.make().strip().toUpperCase(Locale.ROOT);
        String model = manual.model() == null || manual.model().isBlank() ? null
                : manual.model().strip().toUpperCase(Locale.ROOT);
        if (model != null && !model.startsWith(make + ".")) {
            throw invalid("model");
        }
        TireSize tire = null;
        if (manual.tireSize() != null && !manual.tireSize().isBlank()) {
            tire = TireSize.parse(manual.tireSize()).orElseThrow(() -> invalid("tireSize"));
        }
        return forVehicle(resolve("MANUAL", make, model, null, null, manual.year(), drivetrain(manual.drivetrain()),
                "MANUAL", body(manual.bodyType()), "MANUAL", tire, "MANUAL", null), paging);
    }

    Resolved listing(UUID listingId) {
        MarketListing listing = listingMarket.findListing(listingId).filter(MarketListing::isPublished)
                .orElseThrow(VehicleFitService::vehicleNotFound);
        String model = listing.catalogModelCode();
        String make = model != null && model.contains(".") ? model.substring(0, model.indexOf('.'))
                : makeCode(listing.brand());
        if (model == null) {
            model = modelCode(make, listing.model());
        }
        String drive = listing.drivetrain() != null && DriveRequirement.DRIVETRAINS.contains(listing.drivetrain())
                ? listing.drivetrain() : null;
        return resolve("LISTING", make, model, listing.brand(), listing.model(), listing.modelYear(), drive,
                "LISTING", listing.bodyType(), "LISTING", null, null, listing.coverPhotoUrl());
    }

    // ---------- profile ----------

    /**
     * Completes what the source says with Motoria's model data (wheel spec) and the factory tire size.
     *
     * @param brandName text of the make (garage, listing) for the tire size reference; null to use the catalog name
     */
    Resolved resolve(String source, String make, String model, String brandName, String modelName, Integer year,
                     String drivetrain, String driveSource, String bodyType, String bodySource, TireSize tire,
                     String tireSource, String photoUrl) {
        Map<String, String> names = new HashMap<>();
        List<String> codes = new ArrayList<>();
        if (make != null) {
            codes.add(make);
        }
        if (model != null) {
            codes.add(model);
        }
        if (!codes.isEmpty()) {
            names.putAll(categoryService.names(codes));
        }
        String makeName = names.getOrDefault(make, brandName);
        String shownModel = names.getOrDefault(model, modelName);
        Optional<WheelSpec> spec = wheelSpecs.find(make, model, year);
        String drive = drivetrain;
        String driveFrom = drive == null ? null : driveSource;
        if (drive == null && spec.isPresent() && spec.get().getDrivetrain() != null) {
            drive = spec.get().getDrivetrain();
            driveFrom = "SPEC";
        }
        String body = bodyType;
        String bodyFrom = body == null ? null : bodySource;
        if (body == null && spec.isPresent() && spec.get().getBodyType() != null) {
            body = spec.get().getBodyType();
            bodyFrom = "SPEC";
        }
        TireSize size = tire;
        String tireFrom = size == null ? null : tireSource;
        if (size == null) {
            String factory = fitments.sizeFor(brandName != null ? brandName : makeName,
                    modelName != null ? modelName : shownModel, year).orElse(null);
            size = size(factory);
            tireFrom = size == null ? null : "FITMENT";
        }
        if (size == null && spec.isPresent()) {
            size = size(spec.get().getTireSize());
            tireFrom = size == null ? null : "SPEC";
        }
        StringBuilder title = new StringBuilder();
        for (String part : new String[] {makeName, shownModel, year == null ? null : String.valueOf(year)}) {
            if (part != null && !part.isBlank()) {
                title.append(title.length() == 0 ? "" : " ").append(part);
            }
        }
        FitViews.Profile profile = new FitViews.Profile(source, title.toString(), make, makeName, model, shownModel,
                year, drive, body, size == null ? null : size.code(), size == null ? null : size.label(),
                spec.map(found -> found.boltPattern().code()).orElse(null),
                spec.map(WheelSpec::getCenterBoreMm).orElse(null), photoUrl,
                new FitViews.Sources(source, driveFrom, bodyFrom, tireFrom, spec.isPresent() ? "SPEC" : null));
        CompatibilityEngine.Vehicle vehicle = new CompatibilityEngine.Vehicle(make, model, year, drive, body, size,
                spec.map(WheelSpec::boltPattern).orElse(null), spec.map(WheelSpec::getCenterBoreMm).orElse(null),
                spec.map(WheelSpec::getOffsetMin).orElse(null), spec.map(WheelSpec::getOffsetMax).orElse(null));
        return new Resolved(profile, vehicle);
    }

    // ---------- sections and kits ----------

    FitViews.ForVehicle forVehicle(Resolved resolved, Paging paging) {
        CategoryDirectory directory = categoryService.directory();
        Map<UUID, PartBrand> brandById = brands.all().stream()
                .collect(Collectors.toMap(PartBrand::getId, Function.identity()));
        List<PartOffer> active = CatalogService.visible(offers.allActive(), directory, brandById);
        Map<UUID, CompatibilityEngine.Verdict> verdicts = new HashMap<>();
        for (PartOffer offer : active) {
            verdicts.put(offer.getId(), CompatibilityEngine.check(resolved.vehicle(), offer, wheel(offer, directory)));
        }
        Map<String, List<PartOffer>> bySection = new LinkedHashMap<>();
        SECTIONS.keySet().forEach(code -> bySection.put(code, new ArrayList<>()));
        bySection.put(OTHERS, new ArrayList<>());
        for (PartOffer offer : active) {
            bySection.get(section(offer.getCategory(), directory)).add(offer);
        }
        Map<UUID, PartsStore> storeById = stores.byIds(active.stream().map(PartOffer::getStoreId).distinct().toList())
                .stream().collect(Collectors.toMap(PartsStore::getId, Function.identity()));
        PartsViewMapper.OfferContext context = new PartsViewMapper.OfferContext(directory,
                categoryService.catalogNames(active), settings.partnerInstallEstimate());
        Function<PartOffer, FitViews.FitOffer> view = offer -> {
            CompatibilityEngine.Verdict verdict = verdicts.get(offer.getId());
            return new FitViews.FitOffer(PartsViewMapper.offer(offer, brandById.get(offer.getBrandId()),
                    storeById.get(offer.getStoreId()), context, offer.sponsoredOn(settings.today()), false,
                    verdict.shown(), false), verdict.status(), verdict.reasons());
        };

        List<FitViews.Section> sections = new ArrayList<>();
        int total = 0;
        for (Map.Entry<String, List<PartOffer>> entry : bySection.entrySet()) {
            List<PartOffer> listed = entry.getValue().stream().filter(offer -> listed(verdicts.get(offer.getId())))
                    .sorted(Comparator.comparing((PartOffer offer) -> rank(verdicts.get(offer.getId()).status()))
                            .thenComparing(offer -> offer.sponsoredOn(settings.today()) ? 0 : 1)
                            .thenComparing(PartOffer::getPrice).thenComparing(PartOffer::getId))
                    .toList();
            int count = (int) listed.stream().filter(offer -> verdicts.get(offer.getId()).shown()).count();
            total += count;
            if (listed.isEmpty() || paging.section() != null && !paging.section().equals(entry.getKey())) {
                continue;
            }
            int page = paging.section() == null ? 0 : paging.page();
            int from = Math.min(page * paging.size(), listed.size());
            int to = Math.min(from + paging.size(), listed.size());
            List<FitViews.FitOffer> noFit = List.of();
            if ("aros".equals(entry.getKey()) && page == 0) {
                noFit = entry.getValue().stream().filter(offer -> {
                    CompatibilityEngine.Verdict verdict = verdicts.get(offer.getId());
                    return verdict.status() == FitStatus.NO_FIT && verdict.reasons().stream()
                            .anyMatch(reason -> USEFUL_NO_FIT.contains(reason.code()));
                }).sorted(Comparator.comparing(PartOffer::getPrice).thenComparing(PartOffer::getId))
                        .limit(MAX_NO_FIT).map(view).toList();
            }
            sections.add(new FitViews.Section(entry.getKey(), count, listed.size(), page, paging.size(),
                    listed.subList(from, to).stream().map(view).toList(), noFit));
        }
        Map<UUID, PartOffer> byId = active.stream().collect(Collectors.toMap(PartOffer::getId, Function.identity()));
        List<FitViews.Kit> kitViews = new ArrayList<>();
        FitViews.Profile profile = resolved.profile();
        for (PartsKit kit : kits.active()) {
            if (kitViews.size() >= MAX_KITS) {
                break;
            }
            if (kit.isMixed()) {
                // add-servicios-carro: a pack with services is shown and bought from «Servicios para su carro».
                continue;
            }
            if (!kit.targets(profile.makeCode(), profile.modelCode(), profile.year(), profile.drivetrain(),
                    profile.bodyType())) {
                continue;
            }
            kit(kit, byId, verdicts, view).ifPresent(kitViews::add);
        }
        return new FitViews.ForVehicle(profile, total, sections, kitViews);
    }

    /**
     * A kit is shown only when every item is active (store active too), has the units the kit takes and fits.
     */
    static Optional<FitViews.Kit> kit(PartsKit kit, Map<UUID, PartOffer> active,
                                      Map<UUID, CompatibilityEngine.Verdict> verdicts,
                                      Function<PartOffer, FitViews.FitOffer> view) {
        List<FitViews.KitLine> lines = new ArrayList<>();
        BigDecimal listTotal = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        Set<UUID> storeIds = new HashSet<>();
        for (PartsKit.Item item : kit.getItems()) {
            PartOffer offer = active.get(item.offerId());
            CompatibilityEngine.Verdict verdict = offer == null ? null : verdicts.get(offer.getId());
            if (offer == null || offer.getStock() < item.quantity() || verdict == null || !verdict.shown()) {
                return Optional.empty();
            }
            BigDecimal line = offer.getPrice().multiply(BigDecimal.valueOf(item.quantity()));
            BigDecimal off = kit.discountOf(line);
            listTotal = listTotal.add(line);
            discount = discount.add(off);
            storeIds.add(offer.getStoreId());
            FitViews.FitOffer shown = view.apply(offer);
            lines.add(new FitViews.KitLine(shown.offer(), item.quantity(), verdict.status(), verdict.reasons(), line,
                    off));
        }
        return Optional.of(new FitViews.Kit(kit.getId(), kit.getName(), kit.getDescription(), kit.getDiscountPct(),
                lines, listTotal, discount, listTotal.subtract(discount), storeIds.size()));
    }

    static boolean listed(CompatibilityEngine.Verdict verdict) {
        if (verdict.shown()) {
            return true;
        }
        return verdict.status() == FitStatus.UNKNOWN && verdict.reasons().stream()
                .noneMatch(reason -> HIDDEN_UNKNOWN.contains(reason.code()));
    }

    private static int rank(FitStatus status) {
        return switch (status) {
            case FITS -> 0;
            case FITS_WITH_NOTE -> 1;
            case UNKNOWN -> 2;
            case NO_FIT -> 3;
        };
    }

    static boolean wheel(PartOffer offer, CategoryDirectory directory) {
        return "aros".equals(directory.root(offer.getCategory()));
    }

    static String section(String category, CategoryDirectory directory) {
        String root = directory.root(category);
        return SECTIONS.entrySet().stream().filter(entry -> entry.getValue().contains(root)).map(Map.Entry::getKey)
                .findFirst().orElse(OTHERS);
    }

    private static Map<String, List<String>> sections() {
        Map<String, List<String>> sections = new LinkedHashMap<>();
        sections.put("offroad", List.of("off-road"));
        sections.put("llantas", List.of("llantas"));
        sections.put("aros", List.of("aros"));
        sections.put("iluminacion", List.of("luces"));
        sections.put("proteccion", List.of("exterior", "seguridad"));
        sections.put("interior", List.of("interior", "audio"));
        sections.put("mantenimiento", List.of("baterias", "aceites-filtros", "frenos", "limpieza"));
        return java.util.Collections.unmodifiableMap(sections);
    }

    // ---------- helpers ----------

    private static String drivetrain(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = value.strip().toUpperCase(Locale.ROOT);
        if (!DriveRequirement.DRIVETRAINS.contains(clean)) {
            throw invalid("drivetrain");
        }
        return clean;
    }

    private static String body(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = value.strip().toUpperCase(Locale.ROOT);
        if (!clean.matches("[A-Z_]{2,30}")) {
            throw invalid("bodyType");
        }
        return clean;
    }

    private static TireSize size(String value) {
        return value == null ? null : TireSize.parse(value).orElse(null);
    }

    /** Catalog code of a make written as text (the catalog's rule: upper case, non-alphanumerics as «-»). */
    static String makeCode(String brand) {
        String slug = slug(brand);
        return slug.isEmpty() ? null : slug;
    }

    static String modelCode(String make, String model) {
        String slug = slug(model);
        return make == null || slug.isEmpty() ? null : make + "." + slug;
    }

    static String slug(String text) {
        if (text == null) {
            return "";
        }
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT);
        return plain.replaceAll("[^A-Z0-9]+", "-").replaceAll("^-+|-+$", "");
    }

    private static NotFoundException vehicleNotFound() {
        return new NotFoundException(PartsErrorCodes.PARTS_VEHICLE_NOT_FOUND, "Vehicle not found");
    }

    private static InvalidRequestException invalid(String field) {
        return new InvalidRequestException(PartsErrorCodes.PARTS_VEHICLE_INVALID, field, List.of(field));
    }
}
