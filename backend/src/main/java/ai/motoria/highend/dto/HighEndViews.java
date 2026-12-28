package ai.motoria.highend.dto;

import ai.motoria.highend.domain.AdvisorRequestKind;
import ai.motoria.highend.domain.AdvisorRequestStatus;
import ai.motoria.highend.domain.CollectionStatus;
import ai.motoria.highend.domain.DocumentKind;
import ai.motoria.highend.domain.DocumentStatus;
import ai.motoria.highend.domain.InspectionKind;
import ai.motoria.highend.domain.ItemOutcome;
import ai.motoria.highend.domain.RegistryMatch;
import ai.motoria.highend.domain.ReservationStatus;
import ai.motoria.highend.domain.RestorationLevel;
import ai.motoria.highend.domain.SegmentOverride;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Views of «Gama alta y colección» (add-gama-alta-coleccion). Why a listing is high-end only goes to the backoffice. */
public final class HighEndViews {

    private HighEndViews() {
    }

    /**
     * Public conditions: the deposit in each currency (it is charged in the listing's currency), the reservation days
     * and the minimum age of a collection vehicle.
     */
    public record Terms(BigDecimal depositAmountCrc, BigDecimal depositAmountUsd, int reservationDays,
                        int collectionMinAgeYears, int inspectionValidDays, String legalNote) {
    }

    /** Labels of a showcase or search card. */
    public record Badge(UUID listingId, boolean highEnd, boolean collection, boolean priceOnRequest,
                        boolean verifiedBuyersOnly, InspectionKind extendedInspection, Instant reservedUntil,
                        RestorationLevel restorationLevel) {
    }

    public record Profile(String engineDescription, Boolean engineOriginal, Boolean numbersMatching,
                          String gearboxDescription, Boolean gearboxOriginal, Boolean factoryPaint, String paintColor,
                          RestorationLevel restorationLevel, Integer restorationYear, String conditionSummary,
                          Integer ownersCount, String ownerStory, RegistryMatch chassisVinStatus,
                          Instant chassisVinCheckedAt) {
    }

    public record Document(UUID id, DocumentKind kind, String title, String detail, DocumentStatus status,
                           String reviewNote, Instant reviewedAt) {
    }

    public record Appraisal(UUID id, BigDecimal amount, BigDecimal rangeMin, BigDecimal rangeMax, String currency,
                            LocalDate appraisedOn, UUID partnerId, String partnerName, String notes) {
    }

    public record InspectionItem(String label, ItemOutcome outcome, String note) {
    }

    public record Inspection(UUID id, InspectionKind kind, UUID partnerId, String partnerName, LocalDate inspectedOn,
                             int pointsChecked, String summary, UUID inspectionId, boolean current,
                             List<InspectionItem> items) {
    }

    /**
     * What the listing page shows. {@code documents} only carries the checked ones to the public; the owner and the
     * backoffice see all. {@code reservedByMe} tells the buyer that the reservation is theirs.
     */
    public record Detail(UUID listingId, boolean highEnd, boolean collection, CollectionStatus collectionStatus,
                         boolean priceOnRequest, boolean verifiedBuyersOnly, Instant reservedUntil,
                         boolean reservedByMe, Profile profile, List<Document> documents, Appraisal appraisal,
                         Inspection inspection, Terms terms, boolean owner) {
    }

    /** The seller's view of the premium options and the collection mark of one listing. */
    public record Seller(UUID listingId, boolean highEnd, CollectionStatus collectionStatus, String collectionNote,
                         boolean priceOnRequest, boolean verifiedBuyersOnly, boolean collectionEligible,
                         int collectionMinAgeYears, Profile profile, List<Document> documents) {
    }

    public record Rules(List<String> premiumMakes, List<String> modelRules, List<String> versionKeywords,
                        boolean priceRuleEnabled, BigDecimal priceThresholdCrc, BigDecimal usdCrcRate,
                        int collectionMinAgeYears, BigDecimal depositAmountCrc, BigDecimal depositAmountUsd,
                        int reservationDays,
                        int inspectionValidDays, String legalNote, Instant updatedAt, String updatedBy) {
    }

    /** Backoffice: why the listing is (or is not) high-end, the manual decision and its collection status. */
    public record BackofficeSegment(UUID listingId, String name, String publicCode, String listingStatus,
                                    BigDecimal price, String currency, Integer modelYear, boolean highEnd,
                                    List<String> reasons, String matchedRule, SegmentOverride override,
                                    String overrideReason, String overrideBy, Instant overrideAt,
                                    CollectionStatus collectionStatus, String collectionNote, boolean priceOnRequest,
                                    boolean verifiedBuyersOnly, Instant evaluatedAt) {
    }

    /** Backoffice: everything about one listing, to review its collection data. */
    public record BackofficeDetail(BackofficeSegment segment, Profile profile, List<Document> documents,
                                   List<Appraisal> appraisals, List<Inspection> inspections) {
    }

    public record Reservation(UUID id, UUID listingId, String listingName, String publicCode, UUID buyerId,
                              BigDecimal amount, String currency, ReservationStatus status, UUID chargeId,
                              Instant paidAt, Instant reservedUntil, String decisionReason, String decidedBy,
                              Instant decidedAt, Instant createdAt) {
    }

    /** The buyer starts the deposit: pay at {@code checkoutUrl} (or the portal's payment page for {@code chargeId}). */
    public record DepositCheckout(UUID reservationId, UUID chargeId, String checkoutUrl, BigDecimal amount,
                                  String currency, int reservationDays) {
    }

    public record AdvisorRequest(UUID id, UUID listingId, String listingName, String publicCode, UUID buyerId,
                                 AdvisorRequestKind kind, String message, AdvisorRequestStatus status,
                                 String handledNote, String handledBy, Instant handledAt, Instant createdAt) {
    }

    public record ContactUrl(String url) {
    }
}
