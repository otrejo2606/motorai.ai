package ai.motoria.listing.domain;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.listing.exception.ListingErrorCodes;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Listing linked to a {@code Vehicle} (design D3). Registry data (brand, model, year, fuel) is copied from the
 * verified vehicle for search; the seller declares price, mileage, province, transmission, equipment, maintenance and
 * negotiation. Column names are explicit; V6 renamed the legacy lower-case columns.
 */
@Entity
@Table(name = "listing", schema = "listing")
public class Listing {

    /** Past the draft: sent to review, published, paused or sold (it went through the registry check). */
    public static final List<ListingStatus> BEYOND_DRAFT = List.of(ListingStatus.PENDING_REVIEW,
            ListingStatus.PUBLISHED, ListingStatus.PAUSED, ListingStatus.SOLD);

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "title", nullable = false, length = 120)
    private String title;

    /**
     * Short public code «MOT-2587» (add-plan-maestro-comercial D1): stable, shown on the page and used in WhatsApp. The
     * database assigns it from a sequence on insert; null only on an entity not yet flushed.
     */
    @Generated
    @Column(name = "public_code", insertable = false, updatable = false, length = 14)
    private String publicCode;

    /**
     * WhatsApp number (digits with country code) the seller chose to receive buyers on for this listing; null when the
     * seller did not give one. Never sent to the public: the portal gets a flag and the click goes through the backend.
     */
    @Column(name = "contact_whatsapp", length = 15)
    private String contactWhatsapp;


    @Column(name = "description", nullable = false, length = 1024)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ListingStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private ListingCategory category;

    /** Private seller or dealer (add-atajos-agencia-premium); set at creation from the DEALER role. */
    @Enumerated(EnumType.STRING)
    @Column(name = "seller_kind", nullable = false, length = 10)
    private SellerKind sellerKind = SellerKind.PRIVATE;

    /** New (0 km) or used; only a dealer marks a listing as new (add-atajos-agencia-premium). */
    @Enumerated(EnumType.STRING)
    @Column(name = "stock", nullable = false, length = 10)
    private VehicleStock stock = VehicleStock.USED;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "price", nullable = false, precision = 18, scale = 2)
    private BigDecimal price;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    // Audit finding 5 (V122): the price in both currencies with the reference rate in force, for the order and the
    // price range of the search. Derived data: see {@link #normalizePrice(BigDecimal)}.
    @Column(name = "price_crc", precision = 18, scale = 2)
    private BigDecimal priceCrc;

    @Column(name = "price_usd", precision = 18, scale = 2)
    private BigDecimal priceUsd;

    @Column(name = "price_fx_rate", precision = 12, scale = 4)
    private BigDecimal priceFxRate;

    // Last fair price verdict for the card of the search (add-disponibilidad-publica-precio-tarjeta, V125): BELOW,
    // WITHIN or ABOVE, null without a range or with low confidence. Derived data written by the ai module with a bulk
    // update through ListingFairPricePort; a change of the price or the currency clears it (see #clearFairPrice()).
    @Column(name = "fair_price_position", length = 10)
    private String fairPricePosition;

    @Column(name = "fair_price_checked_at")
    private Instant fairPriceCheckedAt;

    @Embedded
    private PriceRange recommendedPriceRange;

    @Column(name = "model_year")
    private Integer modelYear;

    @Column(name = "mileage", nullable = false)
    private Integer mileage;

    @Column(name = "brand", length = 80)
    private String brand;

    @Column(name = "model", length = 80)
    private String model;

    @Enumerated(EnumType.STRING)
    @Column(name = "fuel", length = 40)
    private Fuel fuel;

    @Enumerated(EnumType.STRING)
    @Column(name = "province", length = 40)
    private Province province;

    /** Canton, optional district and their approximate point (add-ubicacion-cercania); null when not chosen. */
    @Embedded
    private ListingPlace place;

    @Enumerated(EnumType.STRING)
    @Column(name = "transmission", length = 20)
    private Transmission transmission;

    @Enumerated(EnumType.STRING)
    @Column(name = "trust_level", nullable = false, length = 30)
    private TrustLevel trustLevel;

    /** Open or paid charge of the publication (add-publicacion-pagada); null while there is none. */
    @Column(name = "publication_charge_id")
    private UUID publicationChargeId;

    @Column(name = "publication_paid_at")
    private Instant publicationPaidAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "registry_check_status", nullable = false, length = 20)
    private RegistryCheckStatus registryCheckStatus = RegistryCheckStatus.NOT_REQUESTED;

    @Column(name = "registry_check_attempts", nullable = false)
    private int registryCheckAttempts;

    /** Last attempt of the registry check, or when it finished. */
    @Column(name = "registry_checked_at")
    private Instant registryCheckedAt;

    /** Whether the seller is the registry owner; null until the registry was checked. */
    @Enumerated(EnumType.STRING)
    @Column(name = "seller_ownership", length = 10)
    private OwnershipMatch sellerOwnership;

    /** Declared values the registry replaced, comma separated (BRAND, MODEL, YEAR, FUEL); null when none. */
    @Column(name = "registry_corrections", length = 60)
    private String registryCorrections;

    // The former free list declared_equipment (V6) is no longer mapped: V11 copied its codes to vehicle_features and
    // gave the column a default; it stays in the table as history only (add-caracteristicas-vehiculo, design D2).

    @Column(name = "maintenance_history", length = 2000)
    private String maintenanceHistory;

    @Column(name = "negotiable", nullable = false)
    private boolean negotiable;

    /** Codes of {@link VehicleFeature} in catalog order (add-caracteristicas-vehiculo, V11). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vehicle_features", nullable = false, columnDefinition = "jsonb")
    private List<String> vehicleFeatures = new ArrayList<>();

    @Column(name = "features_extra", length = VehicleFeatureCatalog.EXTRA_MAX_LENGTH)
    private String featuresExtra;

    /** Marchamo (circulation tax) paid, declared by the seller; null = not declared. */
    @Column(name = "tax_paid")
    private Boolean taxPaid;

    /** Revision Tecnica Vehicular (RTV) current, declared by the seller; null = not declared. */
    @Column(name = "inspection_current")
    private Boolean inspectionCurrent;

    // Technical sheet declared by the seller (V11); null = not declared.
    @Enumerated(EnumType.STRING)
    @Column(name = "body_type", length = 20)
    private BodyType bodyType;

    @Enumerated(EnumType.STRING)
    @Column(name = "drivetrain", length = 20)
    private Drivetrain drivetrain;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_usage", length = 30)
    private VehicleUsage usage;

    @Enumerated(EnumType.STRING)
    @Column(name = "cargo_body_type", length = 20)
    private CargoBodyType cargoBodyType;

    @Column(name = "cargo_capacity_kg")
    private Integer cargoCapacityKg;

    @Column(name = "axles")
    private Integer axles;

    @Enumerated(EnumType.STRING)
    @Column(name = "cab_type", length = 20)
    private CabType cabType;

    @Column(name = "doors")
    private Integer doors;

    @Column(name = "seats")
    private Integer seats;

    @Enumerated(EnumType.STRING)
    @Column(name = "exterior_color", length = 20)
    private VehicleColor exteriorColor;

    @Enumerated(EnumType.STRING)
    @Column(name = "interior_color", length = 20)
    private InteriorColor interiorColor;

    @Column(name = "engine_displacement_cc")
    private Integer engineDisplacementCc;

    @Column(name = "cylinders")
    private Integer cylinders;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_origin", length = 20)
    private VehicleOrigin origin;

    @Column(name = "electric_range_km")
    private Integer electricRangeKm;

    // Sale terms and plate digit (add-busqueda-dinamica, V13).
    /** "Se recibe vehiculo como parte de pago", declared by the seller; null = not declared. */
    @Column(name = "accepts_trade_in")
    private Boolean acceptsTradeIn;

    /** General condition declared by the seller; null = not declared. */
    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_condition", length = 20)
    private VehicleCondition condition;

    /**
     * Last digit of the vehicle plate (0 to 9), copied from the vehicle when the listing is created or updated; null
     * when the plate does not end in a digit or was not read yet. The full plate is never stored here.
     */
    @Column(name = "plate_last_digit", columnDefinition = "smallint")
    private Integer plateLastDigit;

    // Canonical catalog codes (add-catalogo-vehiculos, V41): null while the text of the registry or of the seller does
    // not match the catalog. Brand and model keep the text as received, so the search falls back to it.
    @Column(name = "catalog_make_code", length = 40)
    private String catalogMakeCode;

    @Column(name = "catalog_model_code", length = 120)
    private String catalogModelCode;

    @Column(name = "catalog_version_code", length = 160)
    private String catalogVersionCode;

    // Sale coordinated by Motoria with an allied notary (add-citas-y-compraventa, V14).
    /** «Incluir la compraventa y el traspaso con el notario aliado de Motoria», chosen by the seller. */
    @Column(name = "includes_notarial_transfer", nullable = false)
    private boolean includesNotarialTransfer;

    /** Who pays the fees and costs of the transfer; null exactly when the transfer is not included. */
    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_cost_payer", length = 10)
    private TransferCostPayer transferCostPayer;

    // Segments of «Gama alta y colección» (add-gama-alta-coleccion): written only by the high-end module through
    // ListingSegmentPort, so the search, the showcase and the public price read them without crossing modules.
    /** Belongs to «Gama alta» (premium make, sport or luxury version, price or a manual inclusion). */
    @Column(name = "high_end", nullable = false)
    private boolean highEnd;

    /** Collection or classic vehicle approved by the backoffice. */
    @Column(name = "collection", nullable = false)
    private boolean collection;

    /** «Precio a consultar»: the price is kept for search and ranges but never shown to the public. */
    @Column(name = "price_on_request", nullable = false)
    private boolean priceOnRequest;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false, length = 255)
    private String createdBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false, length = 255)
    private String updatedBy;

    @OneToMany(mappedBy = "listing", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 50)
    private List<ListingPhoto> photos = new ArrayList<>();

    @Column(name = "certification_id")
    private UUID certificationId;

    @Column(name = "inspection_id")
    private UUID inspectionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "certification_level", length = 30)
    private CertificationLevel certificationLevel;

    @Column(name = "certification_rank", nullable = false)
    private int certificationRank;

    @Column(name = "certified_until")
    private Instant certifiedUntil;

    /** End of the paid featured placement (add-promocion-redes); only the date decides whether it is featured now. */
    @Column(name = "featured_until")
    private Instant featuredUntil;

    /** add-captacion-mercado D1: last time the seller said the vehicle is still for sale. */
    @Column(name = "availability_confirmed_at")
    private Instant availabilityConfirmedAt;

    @Column(name = "availability_reminders", nullable = false)
    private int availabilityReminders;

    @Column(name = "availability_reminded_at")
    private Instant availabilityRemindedAt;

    @Column(name = "paused_at")
    private Instant pausedAt;

    @Column(name = "sold_at")
    private Instant soldAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "sold_via", length = 20)
    private SoldVia soldVia;

    /** add-captacion-mercado D3: price before the last drop, while the "price dropped" label applies. */
    @Column(name = "previous_price")
    private BigDecimal previousPrice;

    @Column(name = "price_dropped_at")
    private Instant priceDroppedAt;

    /* add-sello-trust-verified (design D3): evidence of the three reviews of the seal; shown or not is decided at read time. */
    @Column(name = "seal_registry_at")
    private Instant sealRegistryAt;

    @Column(name = "seal_registry_until")
    private Instant sealRegistryUntil;

    @Column(name = "seal_ai_at")
    private Instant sealAiAt;

    @Column(name = "seal_ai_until")
    private Instant sealAiUntil;

    @Column(name = "seal_mechanical_at")
    private Instant sealMechanicalAt;

    @Column(name = "seal_mechanical_until")
    private Instant sealMechanicalUntil;

    /** Comma separated codes of the critical alerts, null when none. */
    @Column(name = "seal_critical", length = 1000)
    private String sealCritical;

    /** Comma separated codes of the minor observations, null when none. */
    @Column(name = "seal_observations", length = 1000)
    private String sealObservations;

    @Column(name = "seal_evaluated_at")
    private Instant sealEvaluatedAt;

    /** End of the seal last seen ACTIVE by the job; null when it was not active (detects the expiry to notify). */
    @Column(name = "seal_granted_until")
    private Instant sealGrantedUntil;

    /* add-sello-trust-verified (design D7): suspension of the seal and what the backoffice did about it. */
    /** Start of the open suspension, null when the seal is not suspended. */
    @Column(name = "seal_suspended_at")
    private Instant sealSuspendedAt;

    /** Comma separated {@link TrustSealSuspensionReason} of the open suspension, null when none. */
    @Column(name = "seal_suspension_reasons", length = 200)
    private String sealSuspensionReasons;

    /** Comma separated critical codes lifted by the backoffice with a note; shown as observations. */
    @Column(name = "seal_waived", length = 1000)
    private String sealWaived;

    @Column(name = "seal_lifted_at")
    private Instant sealLiftedAt;

    @Column(name = "seal_lifted_by", length = 120)
    private String sealLiftedBy;

    @Column(name = "seal_lift_note", length = 500)
    private String sealLiftNote;

    /* Mileage «por verificar»: the seller explains the difference and the analyst decides (V121). */
    @Column(name = "mileage_explanation", length = 1000)
    private String mileageExplanation;

    @Column(name = "mileage_explanation_at")
    private Instant mileageExplanationAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "mileage_explanation_status", length = 16)
    private MileageExplanationStatus mileageExplanationStatus;

    @Column(name = "mileage_explanation_reviewed_at")
    private Instant mileageExplanationReviewedAt;

    @Column(name = "mileage_explanation_reviewed_by", length = 120)
    private String mileageExplanationReviewedBy;

    /** The analyst closed the inconsistency for the mileage declared then ({@link #mileageReviewClosedKm}). */
    @Column(name = "mileage_review_closed_at")
    private Instant mileageReviewClosedAt;

    @Column(name = "mileage_review_closed_km")
    private Integer mileageReviewClosedKm;

    @Column(name = "mileage_review_closed_by", length = 120)
    private String mileageReviewClosedBy;

    @Column(name = "mileage_review_note", length = 500)
    private String mileageReviewNote;

    /** A new damage reported by the backoffice after the last review; pending until a newer inspection. */
    @Column(name = "seal_damage_reported_at")
    private Instant sealDamageReportedAt;

    @Column(name = "seal_damage_reported_by", length = 120)
    private String sealDamageReportedBy;

    @Column(name = "seal_damage_report_note", length = 500)
    private String sealDamageReportNote;

    protected Listing() {
    }

    public static Listing create(UUID sellerId, UUID vehicleId, String countryCode, ListingCategory category,
                                 String title, String description, BigDecimal price, String currency, Integer mileage) {
        Listing listing = new Listing();
        listing.id = UUID.randomUUID();
        listing.status = ListingStatus.DRAFT;
        listing.sellerId = Objects.requireNonNull(sellerId);
        listing.vehicleId = Objects.requireNonNull(vehicleId);
        listing.countryCode = Objects.requireNonNull(countryCode);
        listing.category = Objects.requireNonNull(category);
        listing.title = title == null ? "" : title;
        listing.description = description == null ? "" : description;
        listing.price = price;
        listing.currency = currency;
        listing.mileage = mileage;
        listing.trustLevel = TrustLevel.NONE;
        listing.createdAt = Instant.now();
        listing.updatedAt = listing.createdAt;
        return listing;
    }

    @PrePersist
    void prePersist() {
        String subject = AuditSubject.current();
        if (createdBy == null) {
            createdBy = subject;
        }
        updatedBy = subject;
    }

    @PreUpdate
    void preUpdate() {
        updatedBy = AuditSubject.current();
    }

    /**
     * Prefill from the vehicle registry data (read only for the seller).
     */
    public void applyVehicleData(String brand, String model, Integer modelYear, Fuel fuel, TrustLevel trustLevel) {
        this.brand = brand;
        this.model = model;
        this.modelYear = modelYear;
        this.fuel = fuel;
        this.trustLevel = trustLevel == null ? TrustLevel.NONE : trustLevel;
        touch();
    }

    public void updateTrustLevel(TrustLevel trustLevel) {
        this.trustLevel = Objects.requireNonNull(trustLevel);
        touch();
    }

    /**
     * Shows a certificate issued by the certification module (F2 design D8). A late or redelivered event of an older
     * certificate never replaces a newer one: the one valid longer wins.
     *
     * @return true when the listing changed
     */
    public boolean applyCertification(UUID certificationId, UUID inspectionId, CertificationLevel level,
                                      Instant validUntil) {
        Objects.requireNonNull(certificationId);
        Objects.requireNonNull(level);
        Objects.requireNonNull(validUntil);
        if (this.certifiedUntil != null && !certificationId.equals(this.certificationId)
                && validUntil.isBefore(this.certifiedUntil)) {
            return false;
        }
        this.certificationId = certificationId;
        this.inspectionId = inspectionId;
        this.certificationLevel = level;
        this.certificationRank = level.rank();
        this.certifiedUntil = validUntil;
        touch();
        return true;
    }

    /**
     * Removes the certificate if the listing still shows it (revoked, expired or superseded).
     *
     * @return true when the listing changed
     */
    public boolean clearCertification(UUID certificationId) {
        if (certificationId == null || !certificationId.equals(this.certificationId)) {
            return false;
        }
        this.certificationId = null;
        this.inspectionId = null;
        this.certificationLevel = null;
        this.certificationRank = 0;
        this.certifiedUntil = null;
        touch();
        return true;
    }

    /**
     * The end of the featured placement while it is still in the future (add-promocion-redes).
     */
    public Optional<Instant> featuredUntil(Instant now) {
        return featuredUntil != null && featuredUntil.isAfter(now) ? Optional.of(featuredUntil) : Optional.empty();
    }

    public boolean isFeatured(Instant now) {
        return featuredUntil(now).isPresent();
    }

    /**
     * Extends the featured placement; a later paid plan never shortens it.
     */
    public void featureUntil(Instant until) {
        if (until == null) {
            throw new IllegalArgumentException("until is required");
        }
        if (featuredUntil == null || until.isAfter(featuredUntil)) {
            featuredUntil = until;
        }
    }

    /**
     * The certification level only while it is valid; an expired certificate is never shown even if the expiry job
     * has not run yet.
     */
    public Optional<CertificationLevel> activeCertificationLevel(Instant now) {
        if (certificationLevel == null || certifiedUntil == null || !certifiedUntil.isAfter(now)) {
            return Optional.empty();
        }
        return Optional.of(certificationLevel);
    }

    public void updateDeclaredData(String title, String description, BigDecimal price, String currency, Integer mileage,
                                   Province province, Transmission transmission, String maintenanceHistory,
                                   boolean negotiable) {
        boolean priceChanged = !sameAmount(this.price, price) || !Objects.equals(this.currency, currency);
        if (priceChanged) {
            clearFairPrice();
        }
        this.title = title == null ? "" : title;
        this.description = description == null ? "" : description;
        this.price = price;
        this.currency = currency;
        this.mileage = mileage;
        this.province = province;
        this.transmission = transmission;
        this.maintenanceHistory = maintenanceHistory;
        this.negotiable = negotiable;
        touch();
    }

    /**
     * Sale terms declared with the listing data (add-busqueda-dinamica, design D7): trade-in and condition. Null means
     * "not declared".
     */
    public void updateSaleTerms(Boolean acceptsTradeIn, VehicleCondition condition) {
        this.acceptsTradeIn = acceptsTradeIn;
        this.condition = condition;
        touch();
    }

    /**
     * Notarial transfer terms (add-citas-y-compraventa, design D9). With the transfer included the payer is required;
     * without it the payer is cleared (the CHECK of V14 asks for both or neither). Allowed while the listing is active
     * (draft, in review or published), so a published seller can still offer the transfer.
     *
     * @throws IllegalArgumentException when the transfer is included without a payer
     * @throws IllegalStateException    when the listing is no longer active
     */
    public void updateNotarialTransfer(boolean include, TransferCostPayer payer) {
        if (!isActive()) {
            throw new IllegalStateException("The transfer terms of a listing in state " + status + " cannot change");
        }
        if (include && payer == null) {
            throw new IllegalArgumentException("A listing with the notarial transfer needs who pays it");
        }
        this.includesNotarialTransfer = include;
        this.transferCostPayer = include ? payer : null;
        touch();
    }

    /**
     * Last digit of the plate (add-busqueda-dinamica, design D6), derived from the vehicle plate with
     * {@link PlateDigit#lastDigit(String)}. Derived data: it does not touch the update time.
     */
    public void applyPlateLastDigit(Integer digit) {
        if (digit != null && (digit < 0 || digit > 9)) {
            throw new IllegalArgumentException("The plate digit must be between 0 and 9");
        }
        this.plateLastDigit = digit;
    }

    /**
     * Catalog codes of the vehicle (add-catalogo-vehiculos, design D4), resolved by the catalog module from the registry
     * text or chosen by the seller. A model needs its make and a version its model; any of them may be null (not
     * matched). Derived data: it does not touch the update time.
     */
    public void applyCatalogCodes(String makeCode, String modelCode, String versionCode) {
        if ((modelCode != null && makeCode == null) || (versionCode != null && modelCode == null)) {
            throw new IllegalArgumentException("A catalog model needs its make and a version its model");
        }
        this.catalogMakeCode = makeCode;
        this.catalogModelCode = modelCode;
        this.catalogVersionCode = versionCode;
    }

    /**
     * Replaces the declared equipment block as a whole (add-caracteristicas-vehiculo, design D4). The caller has
     * already checked it with {@link ListingEquipmentPolicy}: features are stored in catalog order, a blank extra text
     * as null, and null values mean "not declared".
     */
    /**
     * Kind of vehicle chosen by the seller (add-motos-cuadraciclos). Only while editable; changing it drops the
     * equipment and technical sheet values that do not apply to the new kind, so the listing stays valid.
     */
    public void changeCategory(ListingCategory newCategory) {
        ListingCategory target = ListingCategory.orCar(newCategory);
        if (target == category) {
            return;
        }
        this.category = target;
        TechnicalSpecs specs = getTechnicalSpecs();
        List<VehicleFeature> kept = getFeatures().stream()
                .filter(feature -> ListingEquipmentPolicy.applies(feature, specs, fuel, target))
                .toList();
        boolean carFamily = target.isCarFamily();
        TechnicalSpecs pruned = new TechnicalSpecs(
                specs.bodyType() != null && specs.bodyType().fits(target) ? specs.bodyType() : null,
                target.family() == ListingCategory.MOTORCYCLE ? null : specs.drivetrain(),
                specs.usage(),
                carFamily ? specs.cargoBodyType() : null,
                carFamily ? specs.cargoCapacityKg() : null,
                carFamily ? specs.axles() : null,
                carFamily ? specs.cabType() : null,
                carFamily ? specs.doors() : null,
                specs.seats(),
                specs.exteriorColor(),
                carFamily ? specs.interiorColor() : null,
                specs.engineDisplacementCc(),
                specs.cylinders(),
                specs.origin(),
                specs.electricRangeKm());
        updateEquipment(new DeclaredEquipment(kept, featuresExtra, taxPaid, inspectionCurrent, pruned));
    }

    public void updateEquipment(DeclaredEquipment equipment) {
        Objects.requireNonNull(equipment);
        List<String> codes = new ArrayList<>();
        equipment.features().stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted(Comparator.comparingInt(VehicleFeature::ordinal))
                .forEach(feature -> codes.add(feature.name()));
        this.vehicleFeatures = codes;
        String extra = equipment.featuresExtra();
        this.featuresExtra = extra == null || extra.isBlank() ? null : extra.trim();
        this.taxPaid = equipment.taxPaid();
        this.inspectionCurrent = equipment.inspectionCurrent();
        TechnicalSpecs specs = equipment.specs();
        this.bodyType = specs.bodyType();
        this.drivetrain = specs.drivetrain();
        this.usage = specs.usage();
        this.cargoBodyType = specs.cargoBodyType();
        this.cargoCapacityKg = specs.cargoCapacityKg();
        this.axles = specs.axles();
        this.cabType = specs.cabType();
        this.doors = specs.doors();
        this.seats = specs.seats();
        this.exteriorColor = specs.exteriorColor();
        this.interiorColor = specs.interiorColor();
        this.engineDisplacementCc = specs.engineDisplacementCc();
        this.cylinders = specs.cylinders();
        this.origin = specs.origin();
        this.electricRangeKm = specs.electricRangeKm();
        touch();
    }

    public boolean isContentComplete() {
        return title != null && !title.isBlank() && description != null && !description.isBlank();
    }

    public boolean isEditable() {
        return status == ListingStatus.DRAFT;
    }

    public boolean isBeyondDraft() {
        return BEYOND_DRAFT.contains(status);
    }

    public boolean isActive() {
        return status == ListingStatus.DRAFT || status == ListingStatus.PENDING_REVIEW || status == ListingStatus.PUBLISHED
                || status == ListingStatus.PAUSED;
    }

    // ---------- add-captacion-mercado D1: valid until sold ----------

    /** Start of the current availability cycle: the last confirmation, or the publication. */
    public Instant availabilityCycleStart() {
        if (availabilityConfirmedAt != null && (publishedAt == null || availabilityConfirmedAt.isAfter(publishedAt))) {
            return availabilityConfirmedAt;
        }
        return publishedAt;
    }

    /** The seller says it is still for sale: the cycle starts again. */
    public void confirmAvailability(Instant now) {
        if (status != ListingStatus.PUBLISHED && status != ListingStatus.PAUSED) {
            throw new IllegalStateException("Only a published or paused listing can be confirmed, it was " + status);
        }
        availabilityConfirmedAt = now;
        availabilityReminders = 0;
        availabilityRemindedAt = null;
        if (status == ListingStatus.PAUSED) {
            status = ListingStatus.PUBLISHED;
            pausedAt = null;
        }
        touch();
    }

    public void reactivate(Instant now) {
        if (status != ListingStatus.PAUSED) {
            throw new IllegalStateException("Only a paused listing can be reactivated, it was " + status);
        }
        confirmAvailability(now);
    }

    public void availabilityReminderSent(Instant now) {
        ensureState(ListingStatus.PUBLISHED);
        availabilityReminders++;
        availabilityRemindedAt = now;
    }

    /** Hidden, never deleted: the seller did not answer the reminders. */
    public void pauseForSilence(Instant now) {
        ensureState(ListingStatus.PUBLISHED);
        status = ListingStatus.PAUSED;
        pausedAt = now;
        touch();
    }

    // ---------- add-captacion-mercado D3: price changes of a published listing ----------

    /**
     * @return true when the price went down (the people who saved it are told)
     */
    public boolean changePublishedPrice(BigDecimal newPrice, Instant now) {
        if (status != ListingStatus.PUBLISHED && status != ListingStatus.PAUSED) {
            throw new IllegalStateException("Only a published or paused listing can change its price, it was " + status);
        }
        if (newPrice == null || newPrice.signum() <= 0) {
            throw new IllegalArgumentException("The price must be positive");
        }
        if (price != null && newPrice.compareTo(price) == 0) {
            throw new IllegalArgumentException("The price did not change");
        }
        boolean dropped = price != null && newPrice.compareTo(price) < 0;
        if (dropped) {
            // The label compares with the highest recent price, so two small drops still show the full drop.
            previousPrice = priceDroppedAt != null && previousPrice != null ? previousPrice.max(price) : price;
            priceDroppedAt = now;
        } else {
            previousPrice = null;
            priceDroppedAt = null;
        }
        price = newPrice;
        clearFairPrice();
        // Changing the price is also a sign the vehicle is still for sale.
        availabilityConfirmedAt = now;
        availabilityReminders = 0;
        availabilityRemindedAt = null;
        touch();
        return dropped;
    }

    public void attachPhoto(String slot, UUID mediaId, String publicUrl) {
        Optional<ListingPhoto> existing = findPhoto(slot);
        if (existing.isPresent()) {
            existing.get().replace(mediaId, publicUrl);
        } else {
            photos.add(ListingPhoto.create(this, slot, mediaId, publicUrl));
        }
        touch();
    }

    public boolean removePhoto(String slot) {
        boolean removed = photos.removeIf(photo -> photo.getSlot().equals(slot));
        if (removed) {
            touch();
        }
        return removed;
    }

    public Optional<ListingPhoto> findPhoto(String slot) {
        return photos.stream().filter(photo -> photo.getSlot().equals(slot)).findFirst();
    }

    public List<String> photoSlots() {
        return photos.stream().map(ListingPhoto::getSlot).toList();
    }

    /**
     * Slots whose photo must be repeated: angle MISMATCH not accepted by the analyst, or rejected by the analyst
     * (add-captura-guiada-fotos).
     */
    public List<String> photoSlotsToRepeat() {
        return photos.stream().filter(ListingPhoto::mustBeRepeated).map(ListingPhoto::getSlot).toList();
    }

    /**
     * The analyst rejected a photo of a listing waiting for review: it goes back to DRAFT so the seller can repeat it.
     */
    public void returnToDraft() {
        ensureState(ListingStatus.PENDING_REVIEW);
        this.status = ListingStatus.DRAFT;
        touch();
    }

    public void submitForReview() {
        ensureState(ListingStatus.DRAFT);
        this.status = ListingStatus.PENDING_REVIEW;
        touch();
    }

    /**
     * Vehicle data declared by the seller (add-publicacion-pagada): used until the registry confirms or replaces it.
     * Null values keep what the listing had.
     */
    public void declareVehicle(String brand, String model, Integer modelYear, Fuel fuel) {
        if (brand != null) {
            this.brand = brand;
        }
        if (model != null) {
            this.model = model;
        }
        if (modelYear != null) {
            this.modelYear = modelYear;
        }
        if (fuel != null) {
            this.fuel = fuel;
        }
        touch();
    }

    /** Brand, model and year are known (declared or from the registry): required to go to review. */
    public boolean hasVehicleData() {
        return brand != null && !brand.isBlank() && model != null && !model.isBlank() && modelYear != null;
    }

    public boolean isPublicationPaid() {
        return publicationPaidAt != null;
    }

    /** A charge of the publication was opened; the listing stays a DRAFT until it is paid. */
    public void awaitPublicationPayment(UUID chargeId) {
        ensureState(ListingStatus.DRAFT);
        this.publicationChargeId = Objects.requireNonNull(chargeId);
        touch();
    }

    /**
     * The publication was paid: the listing goes to review and the registry check is queued.
     *
     * @return false when the listing can no longer use the payment (another charge, or no longer a DRAFT) and the
     *         charge must be refunded
     */
    public boolean publicationPaid(UUID chargeId, Instant now) {
        if (publicationPaidAt != null && chargeId.equals(publicationChargeId)) {
            return true;
        }
        if (publicationPaidAt != null || !chargeId.equals(publicationChargeId) || status != ListingStatus.DRAFT) {
            return false;
        }
        this.publicationPaidAt = now;
        this.status = ListingStatus.PENDING_REVIEW;
        requestRegistryCheck();
        return true;
    }

    /** The charge expired or failed: the seller can pay again. */
    public void publicationUnpaid(UUID chargeId) {
        if (publicationPaidAt == null && chargeId.equals(publicationChargeId)) {
            this.publicationChargeId = null;
            touch();
        }
    }

    /** Queues the registry check (after the payment, or at once when the publication has no fee). */
    public void requestRegistryCheck() {
        if (registryCheckStatus == RegistryCheckStatus.DONE) {
            return;
        }
        this.registryCheckStatus = RegistryCheckStatus.PENDING;
        this.registryCheckAttempts = 0;
        this.registryCheckedAt = null;
        touch();
    }

    /** The registry is waiting for the analyst: no attempt is counted, the check is tried again later. */
    public void registryCheckPostponed(Instant now) {
        this.registryCheckedAt = now;
        touch();
    }

    /** The registry could not answer; after {@code maxAttempts} the check gives up (UNAVAILABLE, low trust). */
    public void registryCheckFailed(Instant now, int maxAttempts) {
        this.registryCheckAttempts++;
        this.registryCheckedAt = now;
        if (registryCheckAttempts >= maxAttempts) {
            this.registryCheckStatus = RegistryCheckStatus.UNAVAILABLE;
        }
        touch();
    }

    /** The registry has no data for the plate: the check ends with the seller data and low trust. */
    public void registryCheckWithoutData(Instant now) {
        this.registryCheckAttempts++;
        this.registryCheckedAt = now;
        this.registryCheckStatus = RegistryCheckStatus.UNAVAILABLE;
        touch();
    }

    /**
     * The registry data was applied ({@link #applyVehicleData}): records the ownership and what was corrected.
     */
    public void registryChecked(OwnershipMatch ownership, Collection<String> corrections,
                                Instant now) {
        this.sellerOwnership = ownership;
        this.registryCorrections = corrections == null || corrections.isEmpty() ? null : String.join(",", corrections);
        this.registryCheckStatus = RegistryCheckStatus.DONE;
        this.registryCheckedAt = now;
        touch();
    }

    /** Ownership refreshed without a new check (for example the analyst approved the registry later). */
    public void updateSellerOwnership(OwnershipMatch ownership) {
        this.sellerOwnership = ownership;
        touch();
    }

    public void publish() {
        ensureState(ListingStatus.PENDING_REVIEW);
        this.status = ListingStatus.PUBLISHED;
        this.publishedAt = Instant.now();
        touch();
    }

    public void markSold() {
        markSold(null, Instant.now());
    }

    /** add-captacion-mercado D1: a paused listing can also be marked sold; how it was sold is optional. */
    public void markSold(SoldVia via, Instant now) {
        if (status != ListingStatus.PUBLISHED && status != ListingStatus.PAUSED) {
            throw new IllegalStateException("Listing must be in state PUBLISHED but was " + status);
        }
        this.status = ListingStatus.SOLD;
        this.soldAt = now;
        this.soldVia = via;
        this.pausedAt = null;
        touch();
    }

    public void applyRecommendedPriceRange(PriceRange recommendedPriceRange) {
        this.recommendedPriceRange = recommendedPriceRange;
        touch();
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }

    private void ensureState(ListingStatus expected) {
        if (this.status != expected) {
            throw new IllegalStateException("Listing must be in state " + expected + " but was " + status);
        }
    }

    public UUID getId() {
        return id;
    }

    public String getPublicCode() {
        return publicCode;
    }

    public String getContactWhatsapp() {
        return contactWhatsapp;
    }

    /** @param digits normalized digits with country code, or null to stop receiving WhatsApp contacts */
    public void changeContactWhatsapp(String digits) {
        this.contactWhatsapp = digits;
        touch();
    }

    /** Name shown to buyers: the title, or brand, model and year. */
    public String displayName() {
        if (title != null && !title.isBlank()) {
            return title.strip();
        }
        StringBuilder name = new StringBuilder();
        for (Object part : new Object[]{brand, model, modelYear}) {
            if (part != null && !part.toString().isBlank()) {
                if (name.length() > 0) {
                    name.append(' ');
                }
                name.append(part);
            }
        }
        return name.toString();
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public ListingStatus getStatus() {
        return status;
    }

    public ListingCategory getCategory() {
        return category;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getCurrency() {
        return currency;
    }

    /**
     * Recomputes the price in colones and in dollars with the rate in force (audit finding 5). Called by the services
     * after every change of the price or the currency; {@code ListingPriceNormalizer} does the same in bulk when the
     * daily rate changes. Not an edit of the seller: the audit columns are not touched.
     */
    public void normalizePrice(BigDecimal colonesPerDollar) {
        NormalizedPrice normalized = NormalizedPrice.of(price, currency, colonesPerDollar);
        this.priceCrc = normalized.colones();
        this.priceUsd = normalized.dollars();
        this.priceFxRate = normalized.colonesPerDollar();
    }

    public BigDecimal getPriceCrc() {
        return priceCrc;
    }

    public BigDecimal getPriceUsd() {
        return priceUsd;
    }

    public BigDecimal getPriceFxRate() {
        return priceFxRate;
    }

    /**
     * Forgets the fair price verdict (add-disponibilidad-publica-precio-tarjeta): it was computed for another price, so
     * the card shows nothing until the ai module computes it again.
     */
    public void clearFairPrice() {
        this.fairPricePosition = null;
        this.fairPriceCheckedAt = null;
    }

    public String getFairPricePosition() {
        return fairPricePosition;
    }

    public Instant getFairPriceCheckedAt() {
        return fairPriceCheckedAt;
    }

    /** Same amount whatever the scale (4500000 and 4500000.00); two nulls are the same. */
    private static boolean sameAmount(BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return left.compareTo(right) == 0;
    }

    public PriceRange getRecommendedPriceRange() {
        return recommendedPriceRange;
    }

    public Integer getModelYear() {
        return modelYear;
    }

    public Integer getMileage() {
        return mileage;
    }

    public String getBrand() {
        return brand;
    }

    public String getModel() {
        return model;
    }

    public Fuel getFuel() {
        return fuel;
    }

    public Province getProvince() {
        return province;
    }

    /** add-ubicacion-cercania: the canton or district chosen by the seller, empty when not chosen. */
    public Optional<ListingPlace> getPlace() {
        return Optional.ofNullable(place).filter(value -> value.getCantonCode() != null);
    }

    /**
     * Sets the canton (and optional district) of the listing. The place must be of the listing province; a null
     * place clears it. Only the approximate reference point of the place is kept.
     *
     * @throws IllegalArgumentException when the place belongs to another province
     */
    public void locateIn(ai.motoria.common.port.GeoPlace geoPlace) {
        if (geoPlace == null) {
            this.place = null;
            return;
        }
        if (province == null || !province.name().equals(geoPlace.province())) {
            throw new IllegalArgumentException("The canton is not of the listing province");
        }
        this.place = ListingPlace.of(geoPlace);
    }

    public Transmission getTransmission() {
        return transmission;
    }

    public TrustLevel getTrustLevel() {
        return trustLevel;
    }

    public UUID getPublicationChargeId() {
        return publicationChargeId;
    }

    public Instant getPublicationPaidAt() {
        return publicationPaidAt;
    }

    public RegistryCheckStatus getRegistryCheckStatus() {
        return registryCheckStatus;
    }

    public int getRegistryCheckAttempts() {
        return registryCheckAttempts;
    }

    public Instant getRegistryCheckedAt() {
        return registryCheckedAt;
    }

    public OwnershipMatch getSellerOwnership() {
        return sellerOwnership;
    }

    public List<String> registryCorrectionList() {
        return registryCorrections == null ? List.of() : List.of(registryCorrections.split(","));
    }

    public String getMaintenanceHistory() {
        return maintenanceHistory;
    }

    public boolean isNegotiable() {
        return negotiable;
    }

    /**
     * Declared equipment in catalog order; stored codes no longer in the catalog are ignored.
     */
    public List<VehicleFeature> getFeatures() {
        return VehicleFeatureCatalog.fromStored(vehicleFeatures);
    }

    public String getFeaturesExtra() {
        return featuresExtra;
    }

    public Boolean getTaxPaid() {
        return taxPaid;
    }

    /**
     * add-lectura-tive-dekra: the backoffice confirmed the TIVE card of DEKRA; the RTV state it shows (valid and
     * favorable) replaces the one the seller declared.
     */
    public void recordVerifiedInspection(boolean current) {
        this.inspectionCurrent = current;
    }

    public Boolean getInspectionCurrent() {
        return inspectionCurrent;
    }

    /**
     * Technical sheet declared by the seller; every value null when nothing was declared.
     */
    public TechnicalSpecs getTechnicalSpecs() {
        return new TechnicalSpecs(bodyType, drivetrain, usage, cargoBodyType, cargoCapacityKg, axles, cabType, doors,
                seats, exteriorColor, interiorColor, engineDisplacementCc, cylinders, origin, electricRangeKm);
    }

    public Boolean getAcceptsTradeIn() {
        return acceptsTradeIn;
    }

    public VehicleCondition getCondition() {
        return condition;
    }

    public SellerKind getSellerKind() {
        return sellerKind;
    }

    public VehicleStock getStock() {
        return stock;
    }

    /** The listing is published by a dealer account (add-atajos-agencia-premium). */
    public void markSoldByDealer() {
        this.sellerKind = SellerKind.DEALER;
        touch();
    }

    /**
     * New or used (add-atajos-agencia-premium). Null keeps the current mark. Only a dealer may mark a vehicle as new,
     * and a new vehicle carries at most {@link VehicleStock#NEW_MAX_MILEAGE_KM} km.
     */
    public void markStock(VehicleStock value) {
        if (value == null) {
            return;
        }
        if (value == VehicleStock.NEW) {
            if (sellerKind != SellerKind.DEALER) {
                throw new InvalidRequestException(ListingErrorCodes.LISTING_NEW_REQUIRES_DEALER,
                        "Only a dealer can publish a new vehicle", List.of());
            }
            if (mileage != null && mileage > VehicleStock.NEW_MAX_MILEAGE_KM) {
                throw new InvalidRequestException(ListingErrorCodes.LISTING_NEW_MILEAGE_TOO_HIGH,
                        "A new vehicle has at most " + VehicleStock.NEW_MAX_MILEAGE_KM + " km",
                        List.of(String.valueOf(VehicleStock.NEW_MAX_MILEAGE_KM)));
            }
        }
        this.stock = value;
        touch();
    }

    public Integer getPlateLastDigit() {
        return plateLastDigit;
    }

    public boolean isHighEnd() {
        return highEnd;
    }

    public boolean isCollection() {
        return collection;
    }

    public boolean isPriceOnRequest() {
        return priceOnRequest;
    }

    /**
     * The only place that decides what price leaves the module (add-gama-alta-coleccion, «Precio a consultar»): null
     * for such a listing unless the reader is its owner or the backoffice. Every public read (detail, cards, market
     * snapshots, financing, alerts, notices) goes through here.
     *
     * @param privileged the reader is the owner or the backoffice
     */
    public BigDecimal priceFor(boolean privileged) {
        return privileged || !priceOnRequest ? price : null;
    }

    /** {@link #priceFor(boolean)} for a public reader. */
    public BigDecimal publicPrice() {
        return priceFor(false);
    }

    /**
     * add-gama-alta-coleccion: segments decided by the high-end module. «Precio a consultar» only applies to a
     * high-end or collection listing. Does not touch {@code updatedAt}: it is not an edit of the seller.
     *
     * @return whether something changed
     */
    public boolean applySegment(boolean highEndValue, boolean collectionValue, boolean priceOnRequestValue) {
        boolean hidden = priceOnRequestValue && (highEndValue || collectionValue);
        boolean changed = highEnd != highEndValue || collection != collectionValue || priceOnRequest != hidden;
        highEnd = highEndValue;
        collection = collectionValue;
        priceOnRequest = hidden;
        return changed;
    }

    public String getCatalogMakeCode() {
        return catalogMakeCode;
    }

    public String getCatalogModelCode() {
        return catalogModelCode;
    }

    public String getCatalogVersionCode() {
        return catalogVersionCode;
    }

    public boolean isIncludesNotarialTransfer() {
        return includesNotarialTransfer;
    }

    public TransferCostPayer getTransferCostPayer() {
        return transferCostPayer;
    }

    public Instant getAvailabilityConfirmedAt() {
        return availabilityConfirmedAt;
    }

    public int getAvailabilityReminders() {
        return availabilityReminders;
    }

    public Instant getAvailabilityRemindedAt() {
        return availabilityRemindedAt;
    }

    public Instant getPausedAt() {
        return pausedAt;
    }

    public Instant getSoldAt() {
        return soldAt;
    }

    public SoldVia getSoldVia() {
        return soldVia;
    }

    public BigDecimal getPreviousPrice() {
        return previousPrice;
    }

    public Instant getPriceDroppedAt() {
        return priceDroppedAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public UUID getCertificationId() {
        return certificationId;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public CertificationLevel getCertificationLevel() {
        return certificationLevel;
    }

    public int getCertificationRank() {
        return certificationRank;
    }

    public Instant getCertifiedUntil() {
        return certifiedUntil;
    }

    public List<ListingPhoto> getPhotos() {
        return photos;
    }

    /**
     * Stores the evidence of the seal (add-sello-trust-verified) and opens, updates or closes its suspension (design
     * D7). A lifted code stops being lifted once a review no longer reports it, so it suspends again if it comes back.
     *
     * @return true when this evidence opens a new suspension (the backoffice queue and the seller are told once)
     */
    public boolean applyTrustSeal(TrustSealStamp stamp, Instant now) {
        TrustSealStamp value = stamp == null ? TrustSealStamp.EMPTY : stamp;
        List<String> waived = splitCodes(sealWaived).stream().filter(value.criticalReasons()::contains).toList();
        this.sealWaived = joinCodes(waived);
        List<String> open = value.criticalReasons().stream().filter(code -> !waived.contains(code)).toList();
        List<TrustSealSuspensionReason> reasons = TrustSealSuspensionReason.of(open);
        boolean opened = !reasons.isEmpty() && sealSuspendedAt == null;
        if (reasons.isEmpty()) {
            this.sealSuspendedAt = null;
            this.sealSuspensionReasons = null;
        } else {
            if (opened) {
                this.sealSuspendedAt = now;
            }
            this.sealSuspensionReasons = joinCodes(reasons.stream().map(Enum::name).toList());
        }
        this.sealRegistryAt = value.registryAt();
        this.sealRegistryUntil = value.registryUntil();
        this.sealAiAt = value.aiInspectionAt();
        this.sealAiUntil = value.aiInspectionUntil();
        this.sealMechanicalAt = value.mechanicalReviewAt();
        this.sealMechanicalUntil = value.mechanicalReviewUntil();
        this.sealCritical = joinCodes(value.criticalReasons());
        this.sealObservations = joinCodes(value.observations());
        this.sealEvaluatedAt = now;
        return opened;
    }

    /**
     * The backoffice lifts the suspension with a note (design D7): the critical codes reported now stop suspending the
     * seal and stay visible as observations. A pending damage report is closed too.
     */
    public void liftTrustSealSuspension(String note, String by, Instant now) {
        if (note == null || note.isBlank()) {
            throw new IllegalArgumentException("A note is required to lift the suspension");
        }
        List<String> waived = new ArrayList<>(splitCodes(sealWaived));
        splitCodes(sealCritical).stream().filter(code -> !waived.contains(code)).forEach(waived::add);
        this.sealWaived = joinCodes(waived);
        this.sealSuspendedAt = null;
        this.sealSuspensionReasons = null;
        this.sealLiftedAt = now;
        this.sealLiftedBy = by;
        this.sealLiftNote = note.strip();
        this.sealDamageReportedAt = null;
        this.sealDamageReportedBy = null;
        this.sealDamageReportNote = null;
    }

    /**
     * The seller explains why the declared mileage differs from the technical review card or the history. A new
     * explanation waits for the analyst again; it never closes the inconsistency by itself.
     */
    public void explainMileage(String explanation, Instant now) {
        if (explanation == null || explanation.isBlank()) {
            throw new IllegalArgumentException("An explanation is required");
        }
        this.mileageExplanation = explanation.strip();
        this.mileageExplanationAt = now;
        this.mileageExplanationStatus = MileageExplanationStatus.PENDING;
        this.mileageExplanationReviewedAt = null;
        this.mileageExplanationReviewedBy = null;
        touch();
    }

    /** The analyst accepts the explanation: the inconsistency is closed for the mileage declared now. */
    public void acceptMileageExplanation(String note, String by, Instant now) {
        if (mileageExplanationStatus == null) {
            throw new IllegalStateException("The seller has not explained the mileage");
        }
        this.mileageExplanationStatus = MileageExplanationStatus.ACCEPTED;
        this.mileageExplanationReviewedAt = now;
        this.mileageExplanationReviewedBy = by;
        closeMileageReview(note, by, now, false);
    }

    /** The analyst does not accept the explanation: the inconsistency stays (or goes back to) open. */
    public void rejectMileageExplanation(String note, String by, Instant now) {
        if (mileageExplanationStatus == null) {
            throw new IllegalStateException("The seller has not explained the mileage");
        }
        this.mileageExplanationStatus = MileageExplanationStatus.REJECTED;
        this.mileageExplanationReviewedAt = now;
        this.mileageExplanationReviewedBy = by;
        this.mileageReviewClosedAt = null;
        this.mileageReviewClosedKm = null;
        this.mileageReviewClosedBy = null;
        this.mileageReviewNote = note == null || note.isBlank() ? null : note.strip();
    }

    /** The analyst closes the inconsistency without an explanation of the seller: a note says why. */
    public void closeMileageReview(String note, String by, Instant now) {
        closeMileageReview(note, by, now, true);
    }

    private void closeMileageReview(String note, String by, Instant now, boolean noteRequired) {
        if (noteRequired && (note == null || note.isBlank())) {
            throw new IllegalArgumentException("A note is required to close the mileage review");
        }
        this.mileageReviewClosedAt = now;
        this.mileageReviewClosedKm = mileage;
        this.mileageReviewClosedBy = by;
        this.mileageReviewNote = note == null || note.isBlank() ? null : note.strip();
    }

    /**
     * Whether the analyst already closed the mileage inconsistency for the mileage declared today. Changing the
     * declared mileage reopens the question: the closure was about another number.
     */
    public boolean mileageReviewClosed() {
        return mileageReviewClosedAt != null && java.util.Objects.equals(mileageReviewClosedKm, mileage);
    }

    /** The public may read «El vendedor explicó la diferencia»: accepted, and still about today's mileage. */
    public boolean mileageExplanationAccepted() {
        return mileageExplanationStatus == MileageExplanationStatus.ACCEPTED && mileageReviewClosed();
    }

    public String getMileageExplanation() {
        return mileageExplanation;
    }

    public Instant getMileageExplanationAt() {
        return mileageExplanationAt;
    }

    public MileageExplanationStatus getMileageExplanationStatus() {
        return mileageExplanationStatus;
    }

    public Instant getMileageReviewClosedAt() {
        return mileageReviewClosed() ? mileageReviewClosedAt : null;
    }

    public String getMileageReviewNote() {
        return mileageReviewNote;
    }

    /** The backoffice reports a damage that appeared after the last review (design D7). */
    public void reportTrustSealDamage(String note, String by, Instant now) {
        if (note == null || note.isBlank()) {
            throw new IllegalArgumentException("A note is required to report a damage");
        }
        this.sealDamageReportedAt = now;
        this.sealDamageReportedBy = by;
        this.sealDamageReportNote = note.strip();
    }

    /**
     * Whether a damage report still waits for a review: none of the inspections was decided after it.
     * A newer inspection closes the report (its own findings then decide).
     */
    public boolean trustSealDamageReportPending(Instant latestInspectionAt) {
        if (sealDamageReportedAt == null) {
            return false;
        }
        if (latestInspectionAt != null && latestInspectionAt.isAfter(sealDamageReportedAt)) {
            this.sealDamageReportedAt = null;
            this.sealDamageReportedBy = null;
            this.sealDamageReportNote = null;
            return false;
        }
        return true;
    }

    public Instant getSealSuspendedAt() {
        return sealSuspendedAt;
    }

    public List<TrustSealSuspensionReason> getSealSuspensionReasons() {
        return splitCodes(sealSuspensionReasons).stream().map(TrustSealSuspensionReason::valueOf).toList();
    }

    public List<String> getSealWaived() {
        return splitCodes(sealWaived);
    }

    public Instant getSealLiftedAt() {
        return sealLiftedAt;
    }

    public String getSealLiftedBy() {
        return sealLiftedBy;
    }

    public String getSealLiftNote() {
        return sealLiftNote;
    }

    public Instant getSealDamageReportedAt() {
        return sealDamageReportedAt;
    }

    public String getSealDamageReportedBy() {
        return sealDamageReportedBy;
    }

    public String getSealDamageReportNote() {
        return sealDamageReportNote;
    }

    public TrustSealStamp trustSealStamp() {
        return new TrustSealStamp(sealRegistryAt, sealRegistryUntil, sealAiAt, sealAiUntil, sealMechanicalAt,
                sealMechanicalUntil, splitCodes(sealCritical), splitCodes(sealObservations));
    }

    /** The seal now; an expired review hides it even if the job has not run yet. */
    public TrustSeal trustSeal(Instant now) {
        return TrustSealPolicy.evaluate(trustSealStamp(), splitCodes(sealWaived), sealSuspendedAt, now);
    }

    /**
     * Records whether the seal is active after an evaluation.
     *
     * @return true when the seal was active and is not anymore (the seller is notified once)
     */
    public boolean recordTrustSealState(TrustSeal seal) {
        boolean wasGranted = sealGrantedUntil != null;
        sealGrantedUntil = seal.isActive() ? seal.validUntil() : null;
        return wasGranted && !seal.isActive();
    }

    public Instant getSealGrantedUntil() {
        return sealGrantedUntil;
    }

    public Instant getSealEvaluatedAt() {
        return sealEvaluatedAt;
    }

    private static String joinCodes(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return null;
        }
        StringBuilder joined = new StringBuilder();
        for (String code : codes) {
            if (joined.length() + code.length() + 1 > 1000) {
                break;
            }
            if (joined.length() > 0) {
                joined.append(',');
            }
            joined.append(code);
        }
        return joined.toString();
    }

    private static List<String> splitCodes(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(value.split(",")).map(String::strip).filter(code -> !code.isEmpty()).toList();
    }
}
