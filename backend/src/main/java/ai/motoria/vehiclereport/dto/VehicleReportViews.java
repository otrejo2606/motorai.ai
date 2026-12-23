package ai.motoria.vehiclereport.dto;

import ai.motoria.vehiclereport.domain.SectionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Views of the «Informe Motoria» (add-informe-vehiculo). Every section carries a {@link Meta} with its state, its
 * source and the date of the query. Codes travel as text; the portals translate them. No owner data ever; the complete
 * VIN only for the backoffice; the complete plate only for whoever already knows it.
 */
public final class VehicleReportViews {

    private VehicleReportViews() {
    }

    /**
     * @param status    DISPONIBLE, SIN_DATOS or NO_CONSULTADO
     * @param source    code of the source (REGISTRO_NACIONAL_CREDID, REGISTRO_NACIONAL_PDF, NHTSA, DEMO, MOTORIA,
     *                  COSEVI, US_TITLE_HISTORY...)
     * @param checkedAt when the source was asked or the data observed; null when it was not
     * @param reason    code that explains a SIN_DATOS or NO_CONSULTADO; null when DISPONIBLE
     */
    public record Meta(SectionStatus status, String source, Instant checkedAt, String reason) {

        public static Meta available(String source, Instant checkedAt) {
            return new Meta(SectionStatus.DISPONIBLE, source, checkedAt, null);
        }

        public static Meta noData(String source, Instant checkedAt, String reason) {
            return new Meta(SectionStatus.SIN_DATOS, source, checkedAt, reason);
        }

        public static Meta notChecked(String source, String reason) {
            return new Meta(SectionStatus.NO_CONSULTADO, source, null, reason);
        }
    }

    /**
     * @param context    LISTING, VERIFICATION, GARAGE or BACKOFFICE: where the report was opened from
     * @param audience   PUBLIC, OWNER (the seller, the person who ordered the verification, the owner of the garage
     *                   car) or STAFF
     * @param listingId  listing the report belongs to or refers to (a published one); null when none
     */
    public record Report(String context, String audience, Instant generatedAt, VehicleHeader vehicle, UUID listingId,
                         String listingCode, RegistrySection registry, VinSection vin, RecallsSection recalls,
                         UsHistorySection usHistory, RoadSection road, HistorySection history,
                         HealthyMileageView healthyMileage, CostSection cost) {
    }

    /**
     * @param plate          complete plate, only for whoever already knows it (it typed it, or the backoffice)
     * @param plateLastDigit the only part of the plate the public sees
     * @param vinMasked      manufacturer prefix and the rest hidden
     * @param vin            complete VIN, only for the backoffice
     */
    public record VehicleHeader(String brand, String model, Integer modelYear, String category, String plate,
                                Integer plateLastDigit, String vinMasked, String vin) {
    }

    public record Attribute(String key, String value) {
    }

    /**
     * @param description      text as the registry gave it; null for readers who may not see it
     * @param collisionMention the text contains one of the configured collision words (false when none is configured)
     */
    public record Encumbrance(String type, String description, boolean blocksTransfer, boolean collisionMention) {
    }

    /**
     * One optional datum of the registry.
     *
     * @param value      as the registry sent it; null when absent or when the reader may not see it
     * @param restricted the datum exists but this reader may not read its text
     */
    public record Datum(SectionStatus status, String value, String source, Instant observedAt, boolean restricted,
                        boolean collisionMention) {
    }

    /**
     * @param registryStatus REGISTRY_VERIFIED, REGISTRY_IN_REVIEW, REGISTRY_PENDING or REGISTRY_REJECTED; null when the
     *                       reader may not see the registry data
     */
    public record RegistrySection(Meta meta, String registryStatus, boolean transferBlocked,
                                  List<Attribute> attributes, List<Encumbrance> encumbrances, Datum transferCount,
                                  Datum registrationDate, Datum collisionAnnotation, Datum annotations) {
    }

    /**
     * @param validity VALID, NOT_STANDARD or CHECK_DIGIT_MISMATCH; null without a VIN
     */
    public record VinSection(Meta meta, String validity, DecodedVin decoded) {
    }

    public record DecodedVin(String make, String model, Integer modelYear, String manufacturer, String vehicleType,
                             String bodyClass, String trim, String series, String plantCountry, String plantCity,
                             String fuelType, String displacementLiters, String engineCylinders, String engineModel,
                             String transmission, String driveType, String doors, String notes) {
    }

    /**
     * Recalls of the United States market for the decoded make, model and year: they may not apply to the vehicle in
     * Costa Rica, and an empty list is not a statement about the vehicle.
     */
    public record RecallsSection(Meta meta, String make, String model, Integer modelYear, List<Recall> items) {
    }

    public record Recall(String campaignNumber, LocalDate reportDate, String component, String summary,
                         String consequence, String remedy, String manufacturer, boolean parkIt,
                         boolean parkOutside) {
    }

    /** Title history in the United States: an optional paid third-party service; no provider is contracted. */
    public record UsHistorySection(Meta meta, List<String> brands, String summary) {
    }

    /**
     * Traffic fines and collision reports (COSEVI), technical review (DEKRA) and marchamo.
     *
     * @param fines           always NO_CONSULTADO: there is no service Motoria can query
     * @param marchamoPaid    declared by the seller in the listing; null = not declared or no listing
     * @param rtvCurrent      declared by the seller (or set by a confirmed TIVE card); null = not declared
     * @param declaredAt      last change of the listing that carries the declarations
     * @param technicalReview the TIVE card of DEKRA that Motoria confirmed; null when there is none
     */
    public record RoadSection(Meta fines, Meta declarations, Boolean marchamoPaid, Boolean rtvCurrent,
                              Instant declaredAt, TechnicalReview technicalReview) {
    }

    /**
     * @param outcome FAVORABLE, FAVORABLE_MINOR, UNFAVORABLE or DANGEROUS
     * @param current valid today and favorable
     */
    public record TechnicalReview(LocalDate inspectionDate, LocalDate validUntil, String outcome, boolean current,
                                  Integer odometerKm, Instant confirmedAt) {
    }

    /**
     * @param current the listing the report was opened from
     * @param status  PUBLISHED, PAUSED, SOLD, EXPIRED...
     */
    public record ListingEntry(String code, boolean current, String status, Instant publishedAt, Instant soldAt,
                               BigDecimal price, String currency, BigDecimal previousPrice, Instant priceDroppedAt,
                               Integer mileage) {
    }

    public record InspectionEntry(Instant date, String mode, String level, int fails, int attentions, int damages,
                                  List<String> categories) {
    }

    /** @param source LISTING_DECLARED, INSPECTION_MEASURED or TECHNICAL_REVIEW */
    public record MileagePoint(Instant at, int km, String source) {
    }

    public record MileageInconsistency(MileagePoint earlier, MileagePoint later, int dropKm) {
    }

    /** @param status ACTIVE, INCOMPLETE, EXPIRED or SUSPENDED */
    public record Seal(String status, Instant validUntil, List<String> suspensionReasons) {
    }

    public record HistorySection(Meta meta, List<ListingEntry> listings, List<InspectionEntry> inspections,
                                 List<MileagePoint> mileage, List<MileageInconsistency> mileageInconsistencies,
                                 Seal seal) {
    }

    public record BandPoint(int ageYears, long low, long median, long high) {
    }

    /**
     * «Kilometraje saludable»: where the mileage of the vehicle falls in the range expected for its age.
     *
     * @param classification SUSPICIOUSLY_LOW, LOW, EXPECTED or HIGH; null when the mileage or the year is unknown
     * @param kmSource       LISTING_DECLARED, INSPECTION_MEASURED or TECHNICAL_REVIEW: where {@code km} comes from
     * @param kmPerYear      kilometers per year of age of the vehicle
     * @param median         typical mileage for its age in the comparison group
     * @param basis          what it was compared with: MODEL_YEAR (same make, model and year), BODY_AGE (same body type
     *                       or segment and similar age), SEGMENT (the whole segment) or CONFIGURED_AVERAGE (a general
     *                       estimate: an assumption, not a statistic)
     * @param sampleSize     listings of Motoria in the comparison group
     * @param minSample      listings needed to compare with a group
     * @param segment        CAR, MOTORCYCLE or COMMERCIAL
     * @param comparedBrand  make of the group for MODEL_YEAR; null otherwise
     * @param comparedBodyType body type of the group for BODY_AGE when the vehicle has one; null otherwise
     * @param comparedAgeYears age of the group for BODY_AGE, in whole years; null otherwise
     * @param verify         why the mileage is «por verificar» instead of classified: REVIEW_DECLARED_BELOW (declared
     *                       lower than the confirmed card of the technical review), REVIEW_ODOMETER_ORDER (that card
     *                       prints a current odometer lower than its previous one) or HISTORY_INCONSISTENCY (a mileage
     *                       lower than an earlier one in Motoria); null when nothing asks for it
     * @param review         declared mileage against the card of the technical review; null where it is not computed
     */
    public record HealthyMileageView(Meta meta, String classification, Integer km, String kmSource, Integer modelYear,
                                     Double ageYears, Long kmPerYear, Long low, Long median, Long high, String basis,
                                     int sampleSize, int minSample, String segment, String comparedBrand,
                                     String comparedModel, Integer comparedModelYear, String comparedBodyType,
                                     Integer comparedAgeYears, List<BandPoint> band, String verify,
                                     ReviewMileage review) {

        /** Without the comparison with the technical review. */
        public HealthyMileageView(Meta meta, String classification, Integer km, String kmSource, Integer modelYear,
                                  Double ageYears, Long kmPerYear, Long low, Long median, Long high, String basis,
                                  int sampleSize, int minSample, String segment, String comparedBrand,
                                  String comparedModel, Integer comparedModelYear, String comparedBodyType,
                                  Integer comparedAgeYears, List<BandPoint> band) {
            this(meta, classification, km, kmSource, modelYear, ageYears, kmPerYear, low, median, high, basis,
                    sampleSize, minSample, segment, comparedBrand, comparedModel, comparedModelYear,
                    comparedBodyType, comparedAgeYears, band, null, null);
        }

        public HealthyMileageView withVerification(String verify, ReviewMileage review) {
            return new HealthyMileageView(meta, classification, km, kmSource, modelYear, ageYears, kmPerYear, low,
                    median, high, basis, sampleSize, minSample, segment, comparedBrand, comparedModel,
                    comparedModelYear, comparedBodyType, comparedAgeYears, band, verify, review);
        }
    }

    /**
     * Mileage declared in the listing against the odometer of the card of the technical review (DEKRA) the seller
     * handed over. A datum to verify, never a statement about the vehicle: Motoria queries neither DEKRA nor COSEVI.
     *
     * @param meta              SIN_DATOS (reason NO_REVIEW_CARD) when there is no card to compare with
     * @param status            NO_CARD, NO_DECLARED, CONSISTENT, DECLARED_BELOW_REVIEW or UNUSUAL_INCREASE
     * @param confirmed         an analyst of Motoria confirmed the card; false: only read from the file, shown to the
     *                          seller and the backoffice and never used for the chip nor the trajectory
     * @param readingSource     RULES, AI or MANUAL for an unconfirmed card; null when confirmed
     * @param reviewKm          «odómetro actual» of the card
     * @param previousKm        «odómetro anterior» of the same card, which prints no date for it
     * @param previousHigher    the card prints a current odometer lower than its previous one
     * @param differenceKm      declared minus card
     * @param allowedIncreaseKm most kilometers above the card still coherent for the time elapsed since the review
     * @param maxKmPerYear      yearly kilometers behind {@code allowedIncreaseKm}: an ASSUMPTION, configurable
     */
    public record ReviewMileage(Meta meta, String status, boolean confirmed, String readingSource,
                                LocalDate inspectionDate, Integer reviewKm, Integer previousKm, boolean previousHigher,
                                Integer declaredKm, Integer differenceKm, Long allowedIncreaseKm, int toleranceKm,
                                int maxKmPerYear) {
    }

    /**
     * @param status   ESTIMATED, REFERENCE_BASED, LOW_CONFIDENCE, INSUFFICIENT_DATA or NO_DATA
     * @param position BELOW, WITHIN or ABOVE the range; null without a range
     */
    public record FairPrice(String status, String currency, BigDecimal price, BigDecimal low, BigDecimal center,
                            BigDecimal high, String position, String confidenceLevel, int comparables,
                            Instant computedAt) {
    }

    /**
     * @param sourceName        source the ADMIN declared; null when only the EPA reference exists
     * @param consumptionSource ADMIN or EPA (reference of the US EPA for an equivalent version); null without km/L
     * @param approximate       the EPA figure is of an approximate version
     */
    public record RunningCost(BigDecimal kmPerLiter, BigDecimal maintenancePerYear, String currency,
                              String sourceName, LocalDate sourceDate, String consumptionSource,
                              boolean approximate) {
    }

    /**
     * Fair price and yearly cost of ownership, only with what Motoria has a source for.
     *
     * @param withoutSource costs Motoria has no source for, so they are not shown (MARCHAMO_AMOUNT, FUEL_PRICE,
     *                      INSURANCE, RTV_FEE)
     */
    public record CostSection(Meta meta, FairPrice fairPrice, RunningCost runningCost, List<String> withoutSource) {
    }
}
