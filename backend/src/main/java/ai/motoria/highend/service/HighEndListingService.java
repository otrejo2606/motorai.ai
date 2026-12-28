package ai.motoria.highend.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingSegmentPort;
import ai.motoria.common.port.PartnerPublicSnapshot;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.highend.domain.CollectionDocument;
import ai.motoria.highend.domain.CollectionProfile;
import ai.motoria.highend.domain.CollectionStatus;
import ai.motoria.highend.domain.ExtendedInspection;
import ai.motoria.highend.domain.InspectionKind;
import ai.motoria.highend.domain.ListingSegment;
import ai.motoria.highend.domain.Reservation;
import ai.motoria.highend.domain.SegmentSettings;
import ai.motoria.highend.domain.SpecialistAppraisal;
import ai.motoria.highend.dto.HighEndRequests;
import ai.motoria.highend.dto.HighEndViews;
import ai.motoria.highend.exception.HighEndErrorCodes;
import ai.motoria.highend.repository.CollectionDocumentRepository;
import ai.motoria.highend.repository.CollectionProfileRepository;
import ai.motoria.highend.repository.ExtendedInspectionRepository;
import ai.motoria.highend.repository.ListingSegmentRepository;
import ai.motoria.highend.repository.ReservationRepository;
import ai.motoria.highend.repository.SpecialistAppraisalRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * What a premium or collection listing shows (add-gama-alta-coleccion) and what the backoffice records for it: the
 * collection data and documents, the specialist's appraisal and the extended or specialist inspection.
 */
@ApplicationScoped
public class HighEndListingService {

    public static final int MAX_DOCUMENTS = 20;

    @Inject
    SegmentService segmentService;

    @Inject
    ListingSegmentRepository segments;

    @Inject
    CollectionProfileRepository profiles;

    @Inject
    CollectionDocumentRepository documents;

    @Inject
    SpecialistAppraisalRepository appraisals;

    @Inject
    ExtendedInspectionRepository inspections;

    @Inject
    ReservationRepository reservations;

    @Inject
    ListingSegmentPort listings;

    @Inject
    PartnerSchedulingPort partners;

    // ---------- Public ----------

    @Transactional
    public HighEndViews.Terms terms() {
        return terms(segmentService.settings());
    }

    /** Labels of the cards of the showcase and the search (unknown listings are left out). */
    @Transactional
    public List<HighEndViews.Badge> badges(List<UUID> listingIds) {
        List<UUID> ids = listingIds.stream().distinct().limit(60).toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        SegmentSettings settings = segmentService.settings();
        LocalDate today = LocalDate.now(SegmentService.COSTA_RICA);
        Instant now = Instant.now();
        Map<UUID, InspectionKind> inspected = new HashMap<>();
        for (ExtendedInspection inspection : inspections.byListings(ids)) {
            if (!inspected.containsKey(inspection.getListingId())
                    && inspection.currentOn(today, settings.getInspectionValidDays())) {
                inspected.put(inspection.getListingId(), inspection.getKind());
            }
        }
        Map<UUID, Instant> reserved = new HashMap<>();
        for (Reservation reservation : reservations.activeOf(ids)) {
            if (reservation.reservesOn(now)) {
                reserved.put(reservation.getListingId(), reservation.getReservedUntil());
            }
        }
        Map<UUID, CollectionProfile> byListing = new HashMap<>();
        profiles.list("listingId in ?1", ids).forEach(profile -> byListing.put(profile.getListingId(), profile));
        List<HighEndViews.Badge> badges = new ArrayList<>();
        for (ListingSegment segment : segments.findByIds(ids)) {
            if (!segment.premium()) {
                continue;
            }
            CollectionProfile profile = segment.isCollection() ? byListing.get(segment.getListingId()) : null;
            badges.add(new HighEndViews.Badge(segment.getListingId(), segment.isHighEnd(), segment.isCollection(),
                    segment.effectivePriceOnRequest(), segment.effectiveVerifiedBuyersOnly(),
                    inspected.get(segment.getListingId()), reserved.get(segment.getListingId()),
                    profile == null ? null : profile.getRestorationLevel()));
        }
        return badges;
    }

    /**
     * The premium and collection sections of a listing page. Public viewers only see checked documents; the owner and
     * the backoffice see them all.
     */
    @Transactional
    public HighEndViews.Detail detail(UUID listingId, Optional<UUID> viewer, boolean backoffice) {
        ListingSegmentPort.Facts facts = listings.facts(listingId).orElseThrow(SegmentService::listingNotFound);
        boolean owner = viewer.map(facts.sellerId()::equals).orElse(false);
        if (!facts.published() && !owner && !backoffice) {
            throw SegmentService.listingNotFound();
        }
        SegmentSettings settings = segmentService.settings();
        Optional<ListingSegment> stored = segments.findByIdOptional(listingId);
        ListingSegment segment = stored.orElse(null);
        boolean collection = segment != null && segment.isCollection();
        boolean privileged = owner || backoffice;
        Instant now = Instant.now();
        Optional<Reservation> holding = reservations.holding(listingId).filter(found -> found.reservesOn(now));
        HighEndViews.Profile profile = segment != null && segment.getCollectionStatus() != CollectionStatus.NONE
                && (collection || privileged) ? profiles.findByIdOptional(listingId).map(this::toView).orElse(null) : null;
        List<HighEndViews.Document> documentViews = profile == null ? List.of()
                : documents.byListing(listingId).stream()
                .filter(document -> privileged || document.getStatus().accepted())
                .map(HighEndListingService::toView).toList();
        HighEndViews.Appraisal appraisal = collection || privileged
                ? appraisals.latest(listingId).map(HighEndListingService::toView).orElse(null) : null;
        HighEndViews.Inspection inspection = inspections.latest(listingId)
                .map(found -> toView(found, settings.getInspectionValidDays()))
                .filter(view -> view.current() || privileged).orElse(null);
        return new HighEndViews.Detail(listingId, segment != null && segment.isHighEnd(), collection,
                privileged && segment != null ? segment.getCollectionStatus() : null,
                segment != null && segment.effectivePriceOnRequest(),
                segment != null && segment.effectiveVerifiedBuyersOnly(),
                holding.map(Reservation::getReservedUntil).orElse(null),
                viewer.isPresent() && holding.map(found -> found.getBuyerId().equals(viewer.get())).orElse(false),
                profile, documentViews, appraisal, inspection, terms(settings), owner);
    }

    // ---------- Seller ----------

    @Transactional
    public HighEndViews.Seller sellerView(UUID sellerId, UUID listingId) {
        ListingSegment segment = segmentService.ownSegment(sellerId, listingId);
        return toSellerView(segment);
    }

    @Transactional
    public HighEndViews.Seller changeOptions(UUID sellerId, UUID listingId, HighEndRequests.Options options) {
        return toSellerView(segmentService.changeOptions(sellerId, listingId, options));
    }

    @Transactional
    public HighEndViews.Seller markCollection(UUID sellerId, UUID listingId, HighEndRequests.CollectionMark request) {
        return toSellerView(segmentService.markCollection(sellerId, listingId, request));
    }

    @Transactional
    public HighEndViews.Seller addDocument(UUID sellerId, UUID listingId, HighEndRequests.AddDocument request) {
        ListingSegment segment = segmentService.ownSegment(sellerId, listingId);
        if (segment.getCollectionStatus() == CollectionStatus.NONE) {
            throw new BusinessRuleException(HighEndErrorCodes.HIGH_END_NOT_COLLECTION,
                    "Mark the vehicle as a collection one first");
        }
        if (documents.count("listingId", listingId) >= MAX_DOCUMENTS) {
            throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID,
                    "At most " + MAX_DOCUMENTS + " documents", List.of(String.valueOf(MAX_DOCUMENTS)));
        }
        documents.persist(CollectionDocument.declare(listingId, request.kind(), request.title(), request.detail()));
        return toSellerView(segment);
    }

    @Transactional
    public HighEndViews.Seller removeDocument(UUID sellerId, UUID listingId, UUID documentId) {
        ListingSegment segment = segmentService.ownSegment(sellerId, listingId);
        documents.findByIdOptional(documentId).filter(document -> document.getListingId().equals(listingId))
                .ifPresent(documents::delete);
        return toSellerView(segment);
    }

    // ---------- Backoffice ----------

    @Transactional
    public HighEndViews.BackofficeDetail backofficeDetail(UUID listingId) {
        ListingSegmentPort.Facts facts = listings.facts(listingId).orElseThrow(SegmentService::listingNotFound);
        ListingSegment segment = segmentService.segmentFor(facts);
        int validDays = segmentService.settings().getInspectionValidDays();
        return new HighEndViews.BackofficeDetail(segmentService.toBackoffice(segment),
                profiles.findByIdOptional(listingId).map(this::toView).orElse(null),
                documents.byListing(listingId).stream().map(HighEndListingService::toView).toList(),
                appraisals.list("listingId", io.quarkus.panache.common.Sort.descending("appraisedOn"), listingId)
                        .stream().map(HighEndListingService::toView).toList(),
                inspections.list("listingId", io.quarkus.panache.common.Sort.descending("inspectedOn"), listingId)
                        .stream().map(found -> toView(found, validDays)).toList());
    }

    @Transactional
    public HighEndViews.BackofficeDetail checkChassisVin(UUID listingId, HighEndRequests.ChassisVinCheck request,
                                                        String subject) {
        CollectionProfile profile = profiles.findByIdOptional(listingId).orElseThrow(() ->
                new NotFoundException(HighEndErrorCodes.HIGH_END_NOT_COLLECTION, "The listing has no collection data"));
        try {
            profile.checkChassisVin(request.result(), subject, Instant.now());
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID, exception.getMessage());
        }
        return backofficeDetail(listingId);
    }

    @Transactional
    public HighEndViews.BackofficeDetail reviewDocument(UUID documentId, HighEndRequests.DocumentReview request,
                                                       String subject) {
        CollectionDocument document = documents.findByIdOptional(documentId).orElseThrow(() ->
                new NotFoundException(HighEndErrorCodes.HIGH_END_NOT_FOUND, "Document not found"));
        try {
            document.review(request.status(), request.note(), subject, Instant.now());
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID, exception.getMessage());
        }
        return backofficeDetail(document.getListingId());
    }

    @Transactional
    public HighEndViews.BackofficeDetail recordAppraisal(UUID listingId, HighEndRequests.Appraisal request,
                                                        String subject) {
        listings.facts(listingId).orElseThrow(SegmentService::listingNotFound);
        String partnerName = partnerName(request.partnerId(), request.partnerName());
        try {
            appraisals.persist(SpecialistAppraisal.record(listingId, request.amount(), request.rangeMin(),
                    request.rangeMax(), request.currency(), request.appraisedOn(), request.partnerId(), partnerName,
                    request.notes()));
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID, exception.getMessage());
        }
        Log.infov("high_end.appraisal.recorded listing={0} by={1}", listingId, subject);
        return backofficeDetail(listingId);
    }

    @Transactional
    public HighEndViews.BackofficeDetail recordInspection(UUID listingId, HighEndRequests.Inspection request,
                                                         String subject) {
        listings.facts(listingId).orElseThrow(SegmentService::listingNotFound);
        if (request.inspectedOn().isAfter(LocalDate.now(SegmentService.COSTA_RICA))) {
            throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID, "The inspection date is in the future");
        }
        String partnerName = partnerName(request.partnerId(), request.partnerName());
        inspections.persist(ExtendedInspection.record(listingId, request.kind(), request.partnerId(), partnerName,
                request.inspectedOn(), request.pointsChecked(), request.summary(), request.inspectionId(),
                request.items().stream().map(item -> new ExtendedInspection.Item(item.label(), item.outcome(),
                        item.note())).toList()));
        Log.infov("high_end.inspection.recorded listing={0} kind={1} by={2}", listingId, request.kind(), subject);
        return backofficeDetail(listingId);
    }

    /** Pending documents to check, oldest first. */
    @Transactional
    public List<HighEndViews.Document> pendingDocuments() {
        return documents.pending(100).stream().map(HighEndListingService::toView).toList();
    }

    // ---------- Views ----------

    /** An allied workshop of the partner module (its public name), or a name typed by the backoffice. */
    String partnerName(UUID partnerId, String typed) {
        if (partnerId != null) {
            return partners.findPartner(partnerId).map(PartnerPublicSnapshot::name).orElseThrow(() ->
                    new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID, "Unknown partner"));
        }
        if (typed == null || typed.isBlank()) {
            throw new InvalidRequestException(HighEndErrorCodes.HIGH_END_INVALID, "Choose the allied workshop");
        }
        return typed.strip();
    }

    HighEndViews.Terms terms(SegmentSettings settings) {
        return new HighEndViews.Terms(settings.getDepositAmountCrc(), settings.getDepositAmountUsd(),
                settings.getReservationDays(),
                settings.getCollectionMinAgeYears(), settings.getInspectionValidDays(), settings.getLegalNote());
    }

    HighEndViews.Seller toSellerView(ListingSegment segment) {
        int minAge = segmentService.settings().getCollectionMinAgeYears();
        Integer year = listings.facts(segment.getListingId()).map(ListingSegmentPort.Facts::modelYear).orElse(null);
        return new HighEndViews.Seller(segment.getListingId(), segment.isHighEnd(), segment.getCollectionStatus(),
                segment.getCollectionNote(), segment.isPriceOnRequest(), segment.isVerifiedBuyersOnly(),
                SegmentService.collectionEligible(year, minAge), minAge,
                profiles.findByIdOptional(segment.getListingId()).map(this::toView).orElse(null),
                documents.byListing(segment.getListingId()).stream().map(HighEndListingService::toView).toList());
    }

    HighEndViews.Profile toView(CollectionProfile profile) {
        return new HighEndViews.Profile(profile.getEngineDescription(), profile.getEngineOriginal(),
                profile.getNumbersMatching(), profile.getGearboxDescription(), profile.getGearboxOriginal(),
                profile.getFactoryPaint(), profile.getPaintColor(), profile.getRestorationLevel(),
                profile.getRestorationYear(), profile.getConditionSummary(), profile.getOwnersCount(),
                profile.getOwnerStory(), profile.getChassisVinStatus(), profile.getChassisVinCheckedAt());
    }

    static HighEndViews.Document toView(CollectionDocument document) {
        return new HighEndViews.Document(document.getId(), document.getKind(), document.getTitle(),
                document.getDetail(), document.getStatus(), document.getReviewNote(), document.getReviewedAt());
    }

    static HighEndViews.Appraisal toView(SpecialistAppraisal appraisal) {
        return new HighEndViews.Appraisal(appraisal.getId(), appraisal.getAmount(), appraisal.getRangeMin(),
                appraisal.getRangeMax(), appraisal.getCurrency(), appraisal.getAppraisedOn(), appraisal.getPartnerId(),
                appraisal.getPartnerName(), appraisal.getNotes());
    }

    static HighEndViews.Inspection toView(ExtendedInspection inspection, int validDays) {
        return new HighEndViews.Inspection(inspection.getId(), inspection.getKind(), inspection.getPartnerId(),
                inspection.getPartnerName(), inspection.getInspectedOn(), inspection.getPointsChecked(),
                inspection.getSummary(), inspection.getInspectionId(),
                inspection.currentOn(LocalDate.now(SegmentService.COSTA_RICA), validDays),
                inspection.itemList().stream().map(item -> new HighEndViews.InspectionItem(item.label(),
                        item.outcome(), item.note())).toList());
    }
}
