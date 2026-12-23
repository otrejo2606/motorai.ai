package ai.motoria.vehiclereport.service;

import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.ListingTrustSealPort;
import ai.motoria.common.port.VehicleInspectionHistoryPort;
import ai.motoria.common.port.VehicleInspectionHistoryPort.InspectionRecord;
import ai.motoria.common.port.VehicleInspectionHistoryPort.OdometerPoint;
import ai.motoria.common.port.VehicleListingHistoryPort;
import ai.motoria.common.port.VehicleListingHistoryPort.ListingRecord;
import ai.motoria.common.port.VehiclePricingPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleRegistryReportPort;
import ai.motoria.common.port.VehicleRegistryReportPort.RegistryReport;
import ai.motoria.common.port.VerificationReportPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.vehiclereport.domain.MileageAnalysis;
import ai.motoria.vehiclereport.domain.ReviewMileageCheck;
import ai.motoria.vehiclereport.domain.SectionStatus;
import ai.motoria.vehiclereport.domain.VinValidator;
import ai.motoria.vehiclereport.dto.VehicleReportViews;
import ai.motoria.vehiclereport.dto.VehicleReportViews.Meta;
import ai.motoria.vehiclereport.exception.VehicleReportErrorCodes;
import ai.motoria.vehiclereport.integration.UsHistoryProvider;
import ai.motoria.vehiclereport.integration.VinData;
import ai.motoria.vehiclereport.service.VinInsightService.VinInsight;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Composes the «Informe Motoria» of a vehicle (add-informe-vehiculo) from what the other modules already hold, through
 * their ports; nothing is queried again nor recomputed here except the VIN (NHTSA, cached). Three doors, each with the
 * access rule of the function it comes from:
 * <ul>
 *     <li>a listing: public while PUBLISHED, like the listing detail; its seller and the backoffice also see it in
 *     other states. A visitor never gets the plate (only its last digit), the VIN nor the text of the annotations;</li>
 *     <li>a delivered verification order: only the person who ordered (and paid) it;</li>
 *     <li>a car of «Mi Garaje»: only its owner; the registry data only when that person already has it (their own
 *     registry lookup or document, or a delivered verification of that plate), otherwise the section says how to get
 *     it. Registering a plate in the garage never gives away what a verification order costs.</li>
 * </ul>
 * Anything else, including another person's order or car, answers the same 404. The report never states that a vehicle
 * had no accidents: a source without data is SIN_DATOS, a source that was not asked is NO_CONSULTADO.
 */
@ApplicationScoped
public class VehicleReportService {

    static final String CONTEXT_LISTING = "LISTING";
    static final String CONTEXT_VERIFICATION = "VERIFICATION";
    static final String CONTEXT_GARAGE = "GARAGE";
    static final String CONTEXT_BACKOFFICE = "BACKOFFICE";

    static final String AUDIENCE_PUBLIC = "PUBLIC";
    static final String AUDIENCE_OWNER = "OWNER";
    static final String AUDIENCE_STAFF = "STAFF";

    static final String SOURCE_MOTORIA = "MOTORIA";
    static final String SOURCE_REGISTRY_CREDID = "REGISTRO_NACIONAL_CREDID";
    static final String SOURCE_REGISTRY_PDF = "REGISTRO_NACIONAL_PDF";
    static final String SOURCE_REGISTRY = "REGISTRO_NACIONAL";
    static final String SOURCE_NHTSA = "NHTSA";
    static final String SOURCE_US_HISTORY = "US_TITLE_HISTORY";
    static final String SOURCE_COSEVI = "COSEVI";
    static final String SOURCE_SELLER = "SELLER_DECLARED";
    /** The card of the technical review (DEKRA, «TIVE») the seller uploaded: a document, not an online query. */
    static final String SOURCE_REVIEW_CARD = "TARJETA_REVISION_TECNICA";

    static final String VERIFY_REVIEW_DECLARED_BELOW = "REVIEW_DECLARED_BELOW";
    static final String VERIFY_REVIEW_ODOMETER_ORDER = "REVIEW_ODOMETER_ORDER";
    static final String VERIFY_HISTORY_INCONSISTENCY = "HISTORY_INCONSISTENCY";

    private static final Set<String> HIDDEN_STATUSES = Set.of("DRAFT", "PENDING_REVIEW", "REJECTED");
    /** Costs of owning a vehicle Motoria has no source for: they are named, never estimated. */
    private static final List<String> COSTS_WITHOUT_SOURCE = List.of("MARCHAMO_AMOUNT", "FUEL_PRICE", "INSURANCE",
            "RTV_FEE");

    @Inject
    CurrentUser currentUser;

    @Inject
    VehicleReportSettings settings;

    @Inject
    VehicleListingHistoryPort listingHistoryPort;

    @Inject
    VehicleRegistryReportPort registryReportPort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    VehicleInspectionHistoryPort inspectionHistoryPort;

    @Inject
    VehiclePricingPort pricingPort;

    @Inject
    ListingTrustSealPort trustSealPort;

    @Inject
    VerificationReportPort verificationReportPort;

    @Inject
    GarageVehiclesPort garageVehiclesPort;

    @Inject
    VinInsightService vinInsightService;

    @Inject
    HealthyMileageService healthyMileageService;

    @Inject
    Instance<UsHistoryProvider> usHistoryProviders;

    /**
     * Who is reading and what they may see.
     *
     * @param registryVisible  the registry data may be shown (and the VIN decoded)
     * @param registryDetails  the text of encumbrances and annotations may be shown
     * @param onlySeller       when set, only the listings of this seller count (a garage car without registry access)
     * @param registryHint     reason shown when the registry is not visible
     */
    record Access(String context, String audience, boolean registryVisible, boolean registryDetails, boolean fullVin,
                  boolean fullPlate, UUID onlySeller, String registryHint) {
    }

    /** Brand, model and year known without the registry (a garage car typed by its owner). */
    record Declared(String brand, String model, Integer modelYear) {
    }

    // ---------- Doors ----------

    public VehicleReportViews.Report forListing(UUID listingId) {
        ListingRecord listing = listingHistoryPort.findListing(listingId).orElseThrow(VehicleReportService::notFound);
        return compose(listingAccess(listing), listing.vehicleId(), listing, null, null);
    }

    /** Only the «kilometraje saludable» of a listing (the chip of the listing page): same access as its report. */
    public VehicleReportViews.HealthyMileageView healthyMileageForListing(UUID listingId) {
        ListingRecord listing = listingHistoryPort.findListing(listingId).orElseThrow(VehicleReportService::notFound);
        Access access = listingAccess(listing);
        List<ListingRecord> listings = visibleListings(listing.vehicleId(), listing, access);
        History history = history(listing.vehicleId(), listings, listing, listing, access);
        return healthyMileage(listing, null, history, null);
    }

    /**
     * Why the mileage of a listing is «por verificar», whoever asks (the trust seal has no reader): only confirmed
     * facts count, so the answer is the same for every audience. Empty when nothing asks to verify it.
     */
    public Optional<String> mileageVerifyReason(UUID listingId) {
        Optional<ListingRecord> found = listingHistoryPort.findListing(listingId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        ListingRecord listing = found.get();
        Access access = new Access(CONTEXT_BACKOFFICE, AUDIENCE_STAFF, true, true, true, true, null, null);
        List<ListingRecord> listings = visibleListings(listing.vehicleId(), listing, access);
        return Optional.ofNullable(history(listing.vehicleId(), listings, listing, listing, access).verify());
    }

    public VehicleReportViews.Report forVerification(UUID orderId) {
        UUID requester = currentUser.id();
        VerificationReportPort.DeliveredReport delivered = verificationReportPort.findDelivered(orderId, requester)
                .orElseThrow(VehicleReportService::notFound);
        boolean hasVehicle = delivered.vehicleId() != null;
        // The person paid for this plate: the registry data is theirs to read, as in the delivered report (public
        // attributes only, never the text of the annotations nor the VIN).
        Access access = new Access(CONTEXT_VERIFICATION, AUDIENCE_OWNER, hasVehicle, false, false, true, null,
                "REGISTRY_NOT_IN_ORDER");
        return compose(access, delivered.vehicleId(), null, delivered.plate(), null);
    }

    public VehicleReportViews.Report forGarageCar(UUID carId) {
        UUID owner = currentUser.id();
        GarageVehiclesPort.GarageVehicle car = garageVehiclesPort.carsOf(owner).stream()
                .filter(candidate -> candidate.id().equals(carId)).findFirst()
                .orElseThrow(VehicleReportService::notFound);
        UUID vehicleId = registryReportPort.findVehicleId(settings.country(), car.plateKey()).orElse(null);
        boolean ownsRegistry = vehicleId != null && vehicleRegistryPort.ownsRegistryData(vehicleId, owner);
        boolean verified = vehicleId != null && verificationReportPort.listDeliveredByPlate(owner, car.plateKey())
                .stream().anyMatch(report -> vehicleId.equals(report.vehicleId()));
        boolean entitled = ownsRegistry || verified;
        Access access = new Access(CONTEXT_GARAGE, AUDIENCE_OWNER, entitled, ownsRegistry, false, true,
                entitled ? null : owner, "REGISTRY_REQUIRES_VERIFICATION");
        return compose(access, vehicleId, null, car.plateKey(), new Declared(car.brand(), car.model(),
                car.modelYear()));
    }

    /** Backoffice: any vehicle, with the complete VIN and the text of the annotations. Audited by the resource. */
    public VehicleReportViews.Report forVehicle(UUID vehicleId) {
        RegistryReport registry = registryReportPort.find(vehicleId).orElseThrow(VehicleReportService::notFound);
        Access access = new Access(CONTEXT_BACKOFFICE, AUDIENCE_STAFF, true, true, true, true, null, null);
        return compose(access, registry.vehicleId(), null, registry.plate(), null);
    }

    private Access listingAccess(ListingRecord listing) {
        boolean staff = currentUser.isBackoffice();
        Optional<UUID> caller = currentUser.optionalId();
        boolean owner = caller.map(id -> id.equals(listing.sellerId())).orElse(false);
        if (!staff && !owner && !listing.published()) {
            // Like the listing detail: only PUBLISHED listings exist for the public.
            throw notFound();
        }
        if (staff) {
            return new Access(CONTEXT_LISTING, AUDIENCE_STAFF, true, true, true, true, null, null);
        }
        if (owner) {
            // R1 of the listing detail: the seller of a draft only sees registry data that is theirs.
            boolean owns = vehicleRegistryPort.ownsRegistryData(listing.vehicleId(), caller.get());
            return new Access(CONTEXT_LISTING, AUDIENCE_OWNER, listing.published() || owns, owns, false, true, null,
                    "REGISTRY_NOT_YOURS");
        }
        return new Access(CONTEXT_LISTING, AUDIENCE_PUBLIC, true, false, false, false, null, null);
    }

    // ---------- Composition ----------

    private VehicleReportViews.Report compose(Access access, UUID vehicleId, ListingRecord current, String plate,
                                              Declared declared) {
        Optional<RegistryReport> registry = vehicleId == null || !access.registryVisible() ? Optional.empty()
                : registryReportPort.find(vehicleId);
        List<ListingRecord> listings = visibleListings(vehicleId, current, access);
        ListingRecord reference = current != null ? current : listings.stream()
                .filter(ListingRecord::published)
                .max(Comparator.comparing(ListingRecord::publishedAt)).orElse(null);
        ListingRecord described = reference != null ? reference
                : listings.isEmpty() ? null : listings.get(listings.size() - 1);

        VehicleReportViews.RegistrySection registrySection = registrySection(registry, access);
        boolean registryShown = registrySection.meta().status() == SectionStatus.DISPONIBLE;
        String vin = registryShown ? registry.flatMap(report -> report.attribute("VIN")).orElse(null) : null;
        VinInsight insight = vinInsight(vin);

        History history = history(vehicleId, listings, current, reference, access);
        VehicleReportViews.VehicleHeader header = header(access, registry.filter(report -> registryShown), described,
                declared, plate, current, insight.vin());
        UUID linked = reference != null && reference.published() ? reference.id()
                : current == null ? null : current.id();

        return new VehicleReportViews.Report(access.context(), access.audience(), Instant.now(), header, linked,
                reference == null ? null : reference.publicCode(),
                registrySection, vinSection(insight, registryShown), recallsSection(insight, registryShown),
                usHistorySection(insight), roadSection(vehicleId, listings, reference), history.section(),
                healthyMileage(described, declared, history, header), costSection(reference, header));
    }

    private List<ListingRecord> visibleListings(UUID vehicleId, ListingRecord current, Access access) {
        if (vehicleId == null) {
            return current == null ? List.of() : List.of(current);
        }
        List<ListingRecord> visible = new ArrayList<>();
        for (ListingRecord listing : listingHistoryPort.listByVehicle(vehicleId)) {
            boolean isCurrent = current != null && current.id().equals(listing.id());
            boolean wasPublic = listing.everPublic() && !HIDDEN_STATUSES.contains(listing.status());
            boolean allowedSeller = access.onlySeller() == null || access.onlySeller().equals(listing.sellerId());
            if (isCurrent || (wasPublic && allowedSeller)) {
                visible.add(listing);
            }
        }
        if (current != null && visible.stream().noneMatch(listing -> listing.id().equals(current.id()))) {
            visible.add(current);
        }
        visible.sort(Comparator.comparing(VehicleReportService::listingDate));
        return visible;
    }

    private static Instant listingDate(ListingRecord listing) {
        return listing.publishedAt() != null ? listing.publishedAt() : listing.createdAt();
    }

    private VehicleReportViews.VehicleHeader header(Access access, Optional<RegistryReport> registry,
                                                    ListingRecord described, Declared declared, String plate,
                                                    ListingRecord current, String normalizedVin) {
        String brand = described != null ? described.brand() : null;
        String model = described != null ? described.model() : null;
        Integer year = described != null ? described.modelYear() : null;
        if (brand == null) {
            brand = registry.flatMap(report -> report.attribute("BRAND")).orElse(null);
        }
        if (model == null) {
            model = registry.flatMap(report -> report.attribute("MODEL")).orElse(null);
        }
        if (year == null) {
            year = registry.flatMap(report -> report.attribute("YEAR")).map(VehicleReportService::toYear).orElse(null);
        }
        if (declared != null) {
            brand = brand != null ? brand : declared.brand();
            model = model != null ? model : declared.model();
            year = year != null ? year : declared.modelYear();
        }
        String fullPlate = !access.fullPlate() ? null
                : plate != null ? plate : registry.map(RegistryReport::plate).orElse(null);
        Integer lastDigit = current != null ? current.plateLastDigit()
                : described != null ? described.plateLastDigit() : null;
        return new VehicleReportViews.VehicleHeader(brand, model, year,
                described == null ? null : described.category(), fullPlate, lastDigit,
                VinValidator.mask(normalizedVin), access.fullVin() ? normalizedVin : null);
    }

    // ---------- 1. Registry ----------

    private VehicleReportViews.RegistrySection registrySection(Optional<RegistryReport> found, Access access) {
        if (found.isEmpty()) {
            return emptyRegistry(Meta.notChecked(SOURCE_REGISTRY,
                    access.registryVisible() ? "REGISTRY_NOT_CHECKED" : access.registryHint()));
        }
        RegistryReport registry = found.get();
        if (!registry.verified()) {
            String reason = switch (registry.status() == null ? "" : registry.status()) {
                case "REGISTRY_IN_REVIEW" -> "REGISTRY_IN_REVIEW";
                case "REGISTRY_REJECTED" -> "REGISTRY_REJECTED";
                default -> "REGISTRY_NOT_CHECKED";
            };
            return emptyRegistry(Meta.notChecked(SOURCE_REGISTRY, reason));
        }
        String source = "AGREEMENT".equals(registry.source()) ? SOURCE_REGISTRY_CREDID : SOURCE_REGISTRY_PDF;
        List<VehicleReportViews.Attribute> attributes = registry.attributes().stream()
                .filter(VehicleRegistryReportPort.Attribute::publicValue)
                .map(attribute -> new VehicleReportViews.Attribute(attribute.key(), attribute.value()))
                .toList();
        List<VehicleReportViews.Encumbrance> encumbrances = registry.encumbrances().stream()
                .map(encumbrance -> new VehicleReportViews.Encumbrance(encumbrance.type(),
                        access.registryDetails() ? encumbrance.description() : null, encumbrance.blocksTransfer(),
                        settings.mentionsCollision(encumbrance.description())))
                .toList();
        return new VehicleReportViews.RegistrySection(Meta.available(source, registry.checkedAt()),
                registry.status(), registry.transferBlocked(), attributes, encumbrances,
                datum(registry, "TRANSFER_COUNT", true), datum(registry, "REGISTRATION_DATE", true),
                datum(registry, "COLLISION_ANNOTATION", access.registryDetails()),
                datum(registry, "ANNOTATIONS", access.registryDetails()));
    }

    /**
     * @param readable the reader may see the text (numbers and dates always; free text only with registry details)
     */
    private VehicleReportViews.Datum datum(RegistryReport registry, String key, boolean readable) {
        return registry.extra(key)
                .map(extra -> new VehicleReportViews.Datum(SectionStatus.DISPONIBLE, readable ? extra.value() : null,
                        extra.source(), extra.observedAt(), !readable, settings.mentionsCollision(extra.value())))
                // The registry was consulted and Motoria did not get this datum: its Credid field is not configured
                // or the answer did not bring it.
                .orElseGet(() -> new VehicleReportViews.Datum(SectionStatus.SIN_DATOS, null, null, null, false,
                        false));
    }

    private static VehicleReportViews.RegistrySection emptyRegistry(Meta meta) {
        VehicleReportViews.Datum none = new VehicleReportViews.Datum(SectionStatus.NO_CONSULTADO, null, null, null,
                false, false);
        return new VehicleReportViews.RegistrySection(meta, null, false, List.of(), List.of(), none, none, none,
                none);
    }

    // ---------- 2. VIN and recalls ----------

    private VinInsight vinInsight(String vin) {
        try {
            return vinInsightService.insight(vin);
        } catch (RuntimeException exception) {
            Log.warnv("VIN insight failed: {0}", exception.getClass().getSimpleName());
            return new VinInsight(VinInsightService.State.UNAVAILABLE, VinValidator.normalize(vin), null, null, null,
                    null, List.of());
        }
    }

    private VehicleReportViews.VinSection vinSection(VinInsight insight, boolean registryShown) {
        Meta meta = vinMeta(insight, registryShown);
        String validity = switch (insight.state()) {
            case NO_VIN -> null;
            case NOT_STANDARD -> VinValidator.Validity.NOT_STANDARD.name();
            case CHECK_DIGIT_MISMATCH -> VinValidator.Validity.CHECK_DIGIT_MISMATCH.name();
            default -> VinValidator.Validity.VALID.name();
        };
        VinData.Decoded decoded = insight.decoded();
        VehicleReportViews.DecodedVin view = decoded == null ? null : new VehicleReportViews.DecodedVin(
                decoded.make(), decoded.model(), decoded.modelYear(), decoded.manufacturer(), decoded.vehicleType(),
                decoded.bodyClass(), decoded.trim(), decoded.series(), decoded.plantCountry(), decoded.plantCity(),
                decoded.fuelType(), decoded.displacementLiters(), decoded.engineCylinders(), decoded.engineModel(),
                decoded.transmission(), decoded.driveType(), decoded.doors(), decoded.notes());
        return new VehicleReportViews.VinSection(meta, validity, view);
    }

    private static Meta vinMeta(VinInsight insight, boolean registryShown) {
        String provider = insight.provider() == null ? SOURCE_NHTSA : insight.provider();
        return switch (insight.state()) {
            case NO_VIN -> Meta.notChecked(SOURCE_NHTSA, registryShown ? "VIN_UNKNOWN" : "VIN_REQUIRES_REGISTRY");
            case NOT_STANDARD -> Meta.noData(SOURCE_NHTSA, null, "VIN_NOT_STANDARD");
            case CHECK_DIGIT_MISMATCH -> Meta.noData(SOURCE_NHTSA, null, "VIN_NOT_US_MARKET");
            case DISABLED -> Meta.notChecked(SOURCE_NHTSA, "PROVIDER_DISABLED");
            case UNAVAILABLE -> Meta.notChecked(SOURCE_NHTSA, "PROVIDER_UNAVAILABLE");
            case NO_DATA -> Meta.noData(provider, insight.fetchedAt(), "VIN_NOT_IN_SOURCE");
            case DECODED -> Meta.available(provider, insight.fetchedAt());
        };
    }

    private VehicleReportViews.RecallsSection recallsSection(VinInsight insight, boolean registryShown) {
        if (insight.state() != VinInsightService.State.DECODED) {
            return new VehicleReportViews.RecallsSection(vinMeta(insight, registryShown), null, null, null,
                    List.of());
        }
        VinData.Decoded decoded = insight.decoded();
        String provider = insight.provider();
        Meta meta = switch (insight.recallsOutcome()) {
            case FOUND -> insight.recalls().isEmpty()
                    ? Meta.noData(provider, insight.fetchedAt(), "NO_RECALLS_LISTED")
                    : Meta.available(provider, insight.fetchedAt());
            case NOT_ASKED -> Meta.noData(provider, insight.fetchedAt(), "MODEL_NOT_DECODED");
            case NO_DATA -> Meta.noData(provider, insight.fetchedAt(), "NO_RECALLS_LISTED");
            case FAILED -> Meta.notChecked(provider, "PROVIDER_UNAVAILABLE");
        };
        List<VehicleReportViews.Recall> items = insight.recalls().stream()
                .map(recall -> new VehicleReportViews.Recall(recall.campaignNumber(), recall.reportDate(),
                        recall.component(), recall.summary(), recall.consequence(), recall.remedy(),
                        recall.manufacturer(), recall.parkIt(), recall.parkOutside()))
                .toList();
        return new VehicleReportViews.RecallsSection(meta, decoded.make(), decoded.model(), decoded.modelYear(),
                items);
    }

    // ---------- 3. History in the United States ----------

    private VehicleReportViews.UsHistorySection usHistorySection(VinInsight insight) {
        if (usHistoryProviders == null || usHistoryProviders.isUnsatisfied() || usHistoryProviders.isAmbiguous()) {
            return new VehicleReportViews.UsHistorySection(
                    Meta.notChecked(SOURCE_US_HISTORY, "PROVIDER_NOT_CONTRACTED"), List.of(), null);
        }
        UsHistoryProvider provider = usHistoryProviders.get();
        if (insight.vin() == null || insight.state() == VinInsightService.State.NO_VIN
                || insight.state() == VinInsightService.State.NOT_STANDARD
                || insight.state() == VinInsightService.State.CHECK_DIGIT_MISMATCH) {
            return new VehicleReportViews.UsHistorySection(Meta.notChecked(provider.name(), "VIN_UNKNOWN"),
                    List.of(), null);
        }
        try {
            return provider.lookup(insight.vin())
                    .map(history -> new VehicleReportViews.UsHistorySection(
                            Meta.available(provider.name(), history.checkedAt()), history.brands(),
                            history.summary()))
                    .orElseGet(() -> new VehicleReportViews.UsHistorySection(
                            Meta.noData(provider.name(), Instant.now(), "VIN_NOT_IN_SOURCE"), List.of(), null));
        } catch (RuntimeException exception) {
            return new VehicleReportViews.UsHistorySection(Meta.notChecked(provider.name(), "PROVIDER_UNAVAILABLE"),
                    List.of(), null);
        }
    }

    // ---------- 4. Fines (COSEVI), RTV (DEKRA) and marchamo ----------

    private VehicleReportViews.RoadSection roadSection(UUID vehicleId, List<ListingRecord> listings,
                                                       ListingRecord reference) {
        Meta fines = Meta.notChecked(SOURCE_COSEVI, "NO_PUBLIC_SERVICE");
        List<UUID> listingIds = listings.stream().map(ListingRecord::id).toList();
        LocalDate today = LocalDate.now(settings.zone());
        VehicleReportViews.TechnicalReview review = inspectionHistoryPort
                .latestTechnicalReview(vehicleId, listingIds)
                .map(card -> new VehicleReportViews.TechnicalReview(card.inspectionDate(), card.validUntil(),
                        card.outcome(), card.validUntil() != null && !card.validUntil().isBefore(today)
                        && ("FAVORABLE".equals(card.outcome()) || "FAVORABLE_MINOR".equals(card.outcome())),
                        card.odometerKm(), card.confirmedAt()))
                .orElse(null);
        Boolean marchamo = reference == null ? null : reference.taxPaid();
        Boolean rtv = reference == null ? null : reference.inspectionCurrent();
        Meta declarations = marchamo == null && rtv == null && review == null
                ? Meta.noData(SOURCE_MOTORIA, null, "NOTHING_DECLARED")
                : Meta.available(review != null ? SOURCE_MOTORIA : SOURCE_SELLER,
                        review != null ? review.confirmedAt() : reference.updatedAt());
        return new VehicleReportViews.RoadSection(fines, declarations, marchamo, rtv,
                reference == null ? null : reference.updatedAt(), review);
    }

    // ---------- 5. History on Motoria ----------

    /**
     * @param review declared mileage against the card of the technical review
     * @param verify why the mileage is «por verificar»; null when nothing asks for it
     */
    record History(VehicleReportViews.HistorySection section, MileageAnalysis.Point latest,
                   VehicleReportViews.ReviewMileage review, String verify) {
    }

    /**
     * @param declaredFrom listing whose declared mileage is compared with the card of the technical review: the one
     *                     the report was opened from or, without it, the published one
     */
    private History history(UUID vehicleId, List<ListingRecord> listings, ListingRecord current,
                            ListingRecord declaredFrom, Access access) {
        Set<UUID> listingIds = new HashSet<>();
        listings.forEach(listing -> listingIds.add(listing.id()));
        boolean publicReader = AUDIENCE_PUBLIC.equals(access.audience());

        List<VehicleReportViews.ListingEntry> entries = listings.stream()
                .map(listing -> new VehicleReportViews.ListingEntry(listing.publicCode(),
                        current != null && current.id().equals(listing.id()), listing.status(),
                        listing.publishedAt(), listing.soldAt(), listing.price(), listing.currency(),
                        listing.previousPrice(), listing.priceDroppedAt(), listing.mileage()))
                .toList();

        List<InspectionRecord> inspections = vehicleId == null ? List.of()
                : inspectionHistoryPort.completedByVehicle(vehicleId).stream()
                        .filter(inspection -> listingIds.contains(inspection.listingId()))
                        // The public only reads the report of an inspection that ended in a certificate.
                        .filter(inspection -> !publicReader || inspection.certified())
                        .toList();
        Set<UUID> inspectionIds = new HashSet<>();
        inspections.forEach(inspection -> inspectionIds.add(inspection.inspectionId()));

        List<MileageAnalysis.Point> points = new ArrayList<>();
        for (ListingRecord listing : listings) {
            if (listing.mileage() != null && listing.mileage() >= 0) {
                points.add(new MileageAnalysis.Point(listingDate(listing), listing.mileage(),
                        MileageAnalysis.Source.LISTING_DECLARED));
            }
        }
        if (vehicleId != null) {
            for (OdometerPoint point : inspectionHistoryPort.measuredOdometer(vehicleId)) {
                if (access.onlySeller() == null || inspectionIds.contains(point.inspectionId())) {
                    points.add(new MileageAnalysis.Point(point.observedAt(), point.km(),
                            MileageAnalysis.Source.INSPECTION_MEASURED));
                }
            }
        }
        // Only the card an analyst confirmed is a reading of the trajectory; a card that was only read is not.
        Optional<VehicleInspectionHistoryPort.TechnicalReview> confirmedCard = inspectionHistoryPort
                .latestTechnicalReview(vehicleId, List.copyOf(listingIds));
        confirmedCard.filter(card -> card.odometerKm() != null && card.inspectionDate() != null)
                .ifPresent(card -> points.add(new MileageAnalysis.Point(
                        card.inspectionDate().atStartOfDay(settings.zone()).toInstant(), card.odometerKm(),
                        MileageAnalysis.Source.TECHNICAL_REVIEW)));
        MileageAnalysis.Result mileage = MileageAnalysis.analyze(points, settings.mileageToleranceKm());

        VehicleReportViews.Seal seal = current == null ? null : trustSealPort.find(current.id())
                .map(snapshot -> new VehicleReportViews.Seal(snapshot.status(), snapshot.validUntil(),
                        snapshot.suspensionReasons()))
                .orElse(null);

        boolean empty = entries.isEmpty() && inspections.isEmpty() && mileage.points().isEmpty();
        Meta meta = empty ? Meta.noData(SOURCE_MOTORIA, Instant.now(), "NO_MOTORIA_HISTORY")
                : Meta.available(SOURCE_MOTORIA, Instant.now());
        VehicleReportViews.HistorySection section = new VehicleReportViews.HistorySection(meta, entries,
                inspections.stream()
                        .map(inspection -> new VehicleReportViews.InspectionEntry(inspection.decidedAt(),
                                inspection.mode(), inspection.finalLevel(), inspection.fails(),
                                inspection.attentions(), inspection.damages(), inspection.failedCategories()))
                        .toList(),
                mileage.points().stream().map(VehicleReportService::point).toList(),
                mileage.inconsistencies().stream()
                        .map(inconsistency -> new VehicleReportViews.MileageInconsistency(
                                point(inconsistency.earlier()), point(inconsistency.later()),
                                inconsistency.dropKm()))
                        .toList(),
                seal);
        MileageAnalysis.Point latest = mileage.points().isEmpty() ? null
                : mileage.points().get(mileage.points().size() - 1);
        VehicleReportViews.ReviewMileage review = reviewMileage(confirmedCard.orElse(null),
                current == null || publicReader ? null : inspectionHistoryPort.pendingTechnicalReview(current.id())
                        .orElse(null),
                declaredFrom == null ? null : declaredFrom.mileage());
        return new History(section, latest, review, verify(review, mileage));
    }

    /**
     * Declared mileage against the card of the technical review (DEKRA) the seller handed over. The confirmed card
     * counts; a card that still waits for the analyst is shown (to the seller and the backoffice) as not confirmed.
     */
    private VehicleReportViews.ReviewMileage reviewMileage(VehicleInspectionHistoryPort.TechnicalReview confirmed,
                                                           VehicleInspectionHistoryPort.UnconfirmedReview pending,
                                                           Integer declaredKm) {
        ReviewMileageCheck.Settings rules = settings.reviewMileage();
        boolean useConfirmed = confirmed != null && confirmed.odometerKm() != null;
        boolean usePending = !useConfirmed && pending != null && pending.odometerKm() != null;
        if (!useConfirmed && !usePending) {
            return new VehicleReportViews.ReviewMileage(Meta.noData(SOURCE_REVIEW_CARD, null, "NO_REVIEW_CARD"),
                    ReviewMileageCheck.Status.NO_CARD.name(), false, null, null, null, null, false, declaredKm, null,
                    null, rules.toleranceKm(), rules.maxKmPerYear());
        }
        LocalDate inspectionDate = useConfirmed ? confirmed.inspectionDate() : pending.inspectionDate();
        Integer reviewKm = useConfirmed ? confirmed.odometerKm() : pending.odometerKm();
        Integer previousKm = useConfirmed ? confirmed.previousOdometerKm() : pending.previousOdometerKm();
        ReviewMileageCheck.Result result = ReviewMileageCheck.evaluate(new ReviewMileageCheck.Input(declaredKm,
                reviewKm, previousKm, inspectionDate, LocalDate.now(settings.zone())), rules);
        return new VehicleReportViews.ReviewMileage(
                Meta.available(SOURCE_REVIEW_CARD, useConfirmed ? confirmed.confirmedAt() : pending.uploadedAt()),
                result.status().name(), useConfirmed, useConfirmed ? null : pending.readingSource(), inspectionDate,
                reviewKm, previousKm, result.previousHigher(), declaredKm, result.differenceKm(),
                result.allowedIncrease(), rules.toleranceKm(), rules.maxKmPerYear());
    }

    /** Only confirmed facts ask to verify the mileage: an unconfirmed card never does. */
    private static String verify(VehicleReportViews.ReviewMileage review, MileageAnalysis.Result mileage) {
        if (review.confirmed() && ReviewMileageCheck.Status.DECLARED_BELOW_REVIEW.name().equals(review.status())) {
            return VERIFY_REVIEW_DECLARED_BELOW;
        }
        if (review.confirmed() && review.previousHigher()) {
            return VERIFY_REVIEW_ODOMETER_ORDER;
        }
        return mileage.inconsistencies().isEmpty() ? null : VERIFY_HISTORY_INCONSISTENCY;
    }

    private static VehicleReportViews.MileagePoint point(MileageAnalysis.Point point) {
        return new VehicleReportViews.MileagePoint(point.at(), point.km(), point.source().name());
    }

    // ---------- Healthy mileage ----------

    private VehicleReportViews.HealthyMileageView healthyMileage(ListingRecord described, Declared declared,
                                                                 History history,
                                                                 VehicleReportViews.VehicleHeader header) {
        String brand = header != null ? header.brand() : described != null ? described.brand() : null;
        String model = header != null ? header.model() : described != null ? described.model() : null;
        Integer year = header != null ? header.modelYear() : described != null ? described.modelYear() : null;
        if (declared != null) {
            brand = brand != null ? brand : declared.brand();
            model = model != null ? model : declared.model();
            year = year != null ? year : declared.modelYear();
        }
        MileageAnalysis.Point latest = history.latest();
        return healthyMileageService.assess(new HealthyMileageService.Subject(
                described == null ? null : described.category(), described == null ? null : described.bodyType(),
                brand, model, year, latest == null ? null : latest.km(),
                latest == null ? null : latest.source().name(), latest == null ? null : latest.at(),
                described != null && ("PUBLISHED".equals(described.status()) || "SOLD".equals(described.status()))
                        ? described.mileage() : null))
                .withVerification(history.verify(), history.review());
    }

    // ---------- 6. Fair price and cost of ownership ----------

    private VehicleReportViews.CostSection costSection(ListingRecord reference,
                                                       VehicleReportViews.VehicleHeader header) {
        VehicleReportViews.FairPrice fairPrice = reference == null || !reference.published() ? null
                : pricingPort.fairPrice(reference.id())
                        .map(price -> new VehicleReportViews.FairPrice(price.status(), price.currency(),
                                price.price(), price.low(), price.center(), price.high(), price.position(),
                                price.confidenceLevel(), price.comparables(), price.computedAt()))
                        .orElse(null);
        VehicleReportViews.RunningCost runningCost = pricingPort
                .runningCost(settings.country(), header.brand(), header.model(), header.modelYear())
                .map(cost -> new VehicleReportViews.RunningCost(cost.kmPerLiter(), cost.maintenancePerYear(),
                        cost.currency(), cost.sourceName(), cost.sourceDate(), cost.consumptionSource(),
                        cost.approximate()))
                .orElse(null);
        Meta meta = fairPrice == null && runningCost == null
                ? Meta.noData(SOURCE_MOTORIA, Instant.now(), "NO_PRICING_DATA")
                : Meta.available(SOURCE_MOTORIA, fairPrice != null ? fairPrice.computedAt() : Instant.now());
        return new VehicleReportViews.CostSection(meta, fairPrice, runningCost, COSTS_WITHOUT_SOURCE);
    }

    private static Integer toYear(String value) {
        try {
            int year = Integer.parseInt(value.trim());
            return year >= 1900 && year <= 2100 ? year : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static NotFoundException notFound() {
        return new NotFoundException(VehicleReportErrorCodes.VEHICLE_REPORT_NOT_FOUND, "Vehicle report not found");
    }
}
