package ai.motoria.listing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.PriceRange;
import ai.motoria.listing.domain.VehicleFeatureCatalog;
import ai.motoria.listing.dto.CreateListingRequest;
import ai.motoria.listing.dto.DeclaredVehicleRequest;
import ai.motoria.listing.dto.ListingEquipmentRequest;
import ai.motoria.listing.dto.ListingResponse;
import ai.motoria.listing.dto.ListingSummaryResponse;
import ai.motoria.listing.dto.ListingTransferTermsRequest;
import ai.motoria.listing.dto.UpdateListingRequest;
import ai.motoria.listing.event.ListingEventProducer;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.exception.ListingInvalidStateException;
import ai.motoria.listing.exception.ListingNotFoundException;
import ai.motoria.listing.integration.AiPriceIntegration;
import ai.motoria.listing.mapper.ListingMapper;
import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import ai.motoria.common.signal.ListingPublishedSignal;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ListingService {

    private static final PolicyFactory PLAIN_TEXT_POLICY = new HtmlPolicyBuilder().toFactory();

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingMapper listingMapper;

    @Inject
    AiPriceIntegration aiPriceIntegration;

    @Inject
    ListingEventProducer listingEventProducer;

    @Inject
    ListingPersistenceService listingPersistenceService;

    @Inject
    ListingAccess listingAccess;

    @Inject
    ListingPublicationGuard listingPublicationGuard;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    ListingVehicleViews listingVehicleViews;

    @Inject
    CurrentUser currentUser;

    @Inject
    Event<ListingPublishedSignal> listingPublishedSignal;

    @Inject
    ListingPublicationSettings publicationSettings;

    @Inject
    ChargePort chargePort;

    @Inject
    NotificationPort notificationPort;

    /**
     * New listing from the sale wizard or the API: the canton is required ({@code LISTING_CANTON_REQUIRED}, HTTP 400),
     * so every new listing can show «a ~N km de usted» and enter «Más cercanos».
     */
    @Audited
    public ListingResponse create(CreateListingRequest request) {
        if (request.cantonCode() == null || request.cantonCode().isBlank()) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_CANTON_REQUIRED,
                    "The canton of a new listing is required", List.of("cantonCode"));
        }
        return createListing(request);
    }

    /**
     * Listing created by the dealer CSV import (ListingImportService): the CSV has no canton column, so the canton is
     * not required there; the dealer adds it when editing (the portal asks for it).
     */
    @Audited
    public ListingResponse createImported(CreateListingRequest request) {
        return createListing(request);
    }

    private ListingResponse createListing(CreateListingRequest request) {
        CreateListingRequest sanitizedRequest = sanitize(request);
        PriceRange priceRange = aiPriceIntegration.recommendPriceRange(sanitizedRequest.price());
        UUID sellerId = currentUser.id();
        return withFee(listingPersistenceService.persistListing(sanitizedRequest, sellerId, priceRange));
    }

    /**
     * Public: only PUBLISHED. The owner and BACKOFFICE/ADMIN see any status (design D9.1 item 2).
     */
    @Transactional
    public ListingResponse getById(UUID listingId) {
        Listing listing = listingRepository.findByIdOptional(listingId)
                .orElseThrow(() -> new ListingNotFoundException(listingId));
        boolean privileged = listingAccess.isPrivilegedViewer(listing);
        if (!privileged && listing.getStatus() != ListingStatus.PUBLISHED) {
            throw new ListingNotFoundException(listingId);
        }
        return view(listing, privileged);
    }

    @Audited
    public ListingResponse update(UUID listingId, UpdateListingRequest request) {
        UpdateListingRequest sanitizedRequest = sanitize(request);
        PriceRange priceRange = aiPriceIntegration.recommendPriceRange(sanitizedRequest.price());
        return withFee(listingPersistenceService.applyUpdate(listingId, sanitizedRequest, priceRange));
    }

    /**
     * Brand, model, year and fuel declared by the seller while the listing is a DRAFT (add-publicacion-pagada). Once
     * the vehicle has verified registry data the official values stay and the declaration is ignored.
     */
    @Audited
    @Transactional
    public ListingResponse declareVehicle(UUID listingId, DeclaredVehicleRequest request) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        if (!listing.isEditable()) {
            throw new ListingInvalidStateException("Only DRAFT listings can change their vehicle data");
        }
        // The official values only count when the seller may see them; otherwise their declaration is kept until the
        // registry check of the listing replaces it.
        boolean verified = listingVehicleViews.forOwnerView(listing)
                .filter(VehicleSnapshot::registryDataVisible)
                .map(VehicleSnapshot::isRegistryVerified)
                .orElse(false);
        if (!verified) {
            listing.declareVehicle(blankToNull(sanitizeText(request.brand())), blankToNull(sanitizeText(request.model())),
                    request.modelYear(), request.fuel());
        }
        return view(listing, true);
    }

    @Audited
    @Transactional
    public ListingResponse submitForReview(UUID listingId) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        if (listing.getStatus() != ListingStatus.DRAFT) {
            throw new ListingInvalidStateException("Listing must be in state DRAFT but was " + listing.getStatus());
        }
        listingPublicationGuard.assertPublishable(listing);
        Optional<BigDecimal> fee = publicationSettings.fee();
        if (fee.isPresent() && !listing.isPublicationPaid()) {
            // add-publicacion-pagada: the listing stays a DRAFT until the charge is paid; the registry is queried
            // only after the payment (ListingPublicationPayments).
            ChargeSnapshot charge = openOrReuseCharge(listing, fee.get());
            ListingResponse response = view(listing, true);
            return response.withPublication(response.publication().withCheckout(charge.checkoutUrl()));
        }
        try {
            listing.submitForReview();
        } catch (IllegalStateException exception) {
            throw new ListingInvalidStateException(exception.getMessage());
        }
        // Free publication (no fee configured), or paid before and back from a photo correction.
        listing.requestRegistryCheck();
        listingEventProducer.listingUpdated(listing);
        return view(listing, true);
    }

    private ChargeSnapshot openOrReuseCharge(Listing listing, BigDecimal fee) {
        Instant now = Instant.now();
        Optional<ChargeSnapshot> open = Optional.ofNullable(listing.getPublicationChargeId())
                .flatMap(chargePort::find)
                .filter(charge -> "PENDING".equals(charge.status())
                        && (charge.expiresAt() == null || charge.expiresAt().isAfter(now)));
        if (open.isPresent()) {
            return open.get();
        }
        if (!chargePort.available(ChargePurpose.LISTING_PUBLICATION)) {
            throw new BusinessRuleException(ListingErrorCodes.LISTING_PAYMENT_NOT_AVAILABLE,
                    "Publishing is not available until online payment is enabled");
        }
        ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.LISTING_PUBLICATION, listing.getId(),
                listing.getSellerId(), fee, publicationSettings.currency(), "Publicación " + describe(listing)));
        listing.awaitPublicationPayment(charge.id());
        return charge;
    }

    private static String describe(Listing listing) {
        String text = (Objects.toString(listing.getBrand(), "") + " " + Objects.toString(listing.getModel(), "") + " "
                + Objects.toString(listing.getModelYear(), "")).trim().replaceAll("\\s+", " ");
        return text.isEmpty() ? "de anuncio" : text;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @Audited
    @Transactional
    public ListingResponse publish(UUID listingId) {
        Listing listing = listingAccess.find(listingId);
        if (listing.getStatus() != ListingStatus.PENDING_REVIEW) {
            throw new ListingInvalidStateException("Listing must be in state PENDING_REVIEW but was " + listing.getStatus());
        }
        listingPublicationGuard.assertPublishable(listing);
        boolean firstPublication = !listingRepository.sellerPublishedBefore(listing.getSellerId(), listing.getId())
                && listing.getPublishedAt() == null;
        try {
            listing.publish();
        } catch (IllegalStateException exception) {
            throw new ListingInvalidStateException(exception.getMessage());
        }
        listingEventProducer.listingPublished(listing);
        // add-captacion-mercado D7/D8: welcome placement and referral reward, in this same transaction.
        listingPublishedSignal.fire(new ListingPublishedSignal(listing.getId(), listing.getSellerId(), firstPublication));
        return view(listing, true);
    }

    /**
     * The analyst sends a listing waiting for review back to the seller (DRAFT) with the reason, which the seller
     * receives in the inbox and by e-mail. An analyst never decides on a listing they sell.
     */
    @Audited
    @Transactional
    public ListingResponse returnToSeller(UUID listingId, String reason) {
        Listing listing = listingAccess.find(listingId);
        if (currentUser.id().equals(listing.getSellerId())) {
            throw new ForbiddenOperationException(ListingErrorCodes.LISTING_SELF_REVIEW_FORBIDDEN,
                    "An analyst cannot review a listing they sell");
        }
        String note = reason == null ? "" : reason.replaceAll("\\p{Cntrl}", " ").strip();
        if (note.isBlank()) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_RETURN_REASON_REQUIRED,
                    "A reason is required to return a listing to the seller");
        }
        if (listing.getStatus() != ListingStatus.PENDING_REVIEW) {
            throw new ListingInvalidStateException("Listing must be in state PENDING_REVIEW but was " + listing.getStatus());
        }
        listing.returnToDraft();
        listingEventProducer.listingUpdated(listing);
        String vehicle = (Objects.toString(listing.getBrand(), "") + " " + Objects.toString(listing.getModel(), "")
                + (listing.getModelYear() == null ? "" : " " + listing.getModelYear())).strip();
        String title = "Revise su anuncio" + (vehicle.isEmpty() ? "" : " " + vehicle) + " antes de publicarlo";
        String body = "Nuestro equipo revisó su anuncio y necesita un ajuste: " + note
                + " Corríjalo y vuelva a enviarlo a revisión; no tiene que pagar de nuevo.";
        notificationPort.notify(listing.getSellerId(), NotificationType.LISTING_RETURNED,
                title.length() > 160 ? title.substring(0, 160) : title,
                body.length() > 600 ? body.substring(0, 597) + "..." : body,
                "/sell?listingId=" + listing.getId());
        return view(listing, true);
    }

    @Audited
    @Transactional
    public ListingResponse markSold(UUID listingId) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        try {
            listing.markSold();
        } catch (IllegalStateException exception) {
            throw new ListingInvalidStateException(exception.getMessage());
        }
        listingEventProducer.listingSold(listing);
        return view(listing, true);
    }

    /**
     * Notarial transfer terms (add-citas-y-compraventa, design D9): only the owner (or an ADMIN), while the listing is
     * active. Unlike the declared data it can change on a published listing, so the seller may offer the transfer
     * later.
     */
    @Audited
    @Transactional
    public ListingResponse updateTransferTerms(UUID listingId, ListingTransferTermsRequest request) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        boolean include = Boolean.TRUE.equals(request.includesNotarialTransfer());
        if (include && request.transferCostPayer() == null) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_TRANSFER_PAYER_REQUIRED,
                    "Who pays the notarial transfer is required");
        }
        try {
            listing.updateNotarialTransfer(include, request.transferCostPayer());
        } catch (IllegalStateException exception) {
            throw new ListingInvalidStateException(exception.getMessage());
        }
        listingEventProducer.listingUpdated(listing);
        return view(listing, true);
    }

    @Audited
    @Transactional
    public ListingResponse requestCertification(UUID listingId) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        listingEventProducer.certificationRequested(listing);
        return view(listing, true);
    }

    @Transactional
    public PageResponse<ListingSummaryResponse> listMine(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        PanacheQuery<Listing> query = listingRepository.findBySeller(currentUser.id(), safePage, safeSize);
        return toPage(query, safePage, safeSize);
    }

    @Transactional
    public PageResponse<ListingSummaryResponse> listForBackoffice(ListingStatus status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        ListingStatus effective = status == null ? ListingStatus.PENDING_REVIEW : status;
        return toPage(listingRepository.findByStatus(effective, safePage, safeSize), safePage, safeSize);
    }

    private PageResponse<ListingSummaryResponse> toPage(PanacheQuery<Listing> query, int page, int size) {
        // Own listings and the backoffice tray: privileged cards (with the vehicle id to resume the wizard).
        List<ListingSummaryResponse> items = query.list().stream()
                .map(listing -> listingMapper.toSummary(listing, true))
                .toList();
        return new PageResponse<>(items, page, size, query.count());
    }

    private ListingResponse view(Listing listing, boolean privileged) {
        return withFee(listingMapper.toResponse(listing,
                listingVehicleViews.forOwnerView(listing).orElse(null), privileged));
    }

    /** add-publicacion-pagada: the seller sees the publication fee before submitting. */
    private ListingResponse withFee(ListingResponse response) {
        if (response == null || response.publication() == null) {
            return response;
        }
        return publicationSettings.fee()
                .map(fee -> response.withPublication(response.publication().withFee(fee, publicationSettings.currency())))
                .orElse(response);
    }

    private CreateListingRequest sanitize(CreateListingRequest request) {
        return new CreateListingRequest(
                request.vehicleId(),
                request.price(),
                request.currency(),
                request.mileage(),
                request.province(),
                request.transmission(),
                sanitizeText(request.maintenanceHistory()),
                request.negotiable(),
                sanitizeText(request.title()),
                sanitizeText(request.description()),
                sanitize(request.equipment()),
                request.acceptsTradeIn(),
                request.condition(),
                request.category(),
                request.stock(),
                request.cantonCode(),
                request.districtCode());
    }

    private UpdateListingRequest sanitize(UpdateListingRequest request) {
        return new UpdateListingRequest(
                request.price(),
                request.currency(),
                request.mileage(),
                request.province(),
                request.transmission(),
                sanitizeText(request.maintenanceHistory()),
                request.negotiable(),
                sanitizeText(request.title()),
                sanitizeText(request.description()),
                sanitize(request.equipment()),
                request.acceptsTradeIn(),
                request.condition(),
                request.category(),
                request.stock(),
                request.cantonCode(),
                request.districtCode());
    }

    /**
     * Only the extra text is free text: codes and single-choice values are checked against their catalogs when stored
     * (HTTP 400 when unknown). Sanitizing can make the extra text longer (HTML entities), so its length is checked
     * again afterwards. A null block keeps the meaning "leave the equipment as it is".
     */
    private ListingEquipmentRequest sanitize(ListingEquipmentRequest equipment) {
        if (equipment == null) {
            return null;
        }
        return new ListingEquipmentRequest(
                equipment.features(),
                VehicleFeatureCatalog.checkExtra(sanitizeText(equipment.featuresExtra())),
                equipment.taxPaid(),
                equipment.inspectionCurrent(),
                equipment.bodyType(),
                equipment.drivetrain(),
                equipment.usage(),
                equipment.cargoBodyType(),
                equipment.cargoCapacityKg(),
                equipment.axles(),
                equipment.cabType(),
                equipment.doors(),
                equipment.seats(),
                equipment.exteriorColor(),
                equipment.interiorColor(),
                equipment.engineDisplacementCc(),
                equipment.cylinders(),
                equipment.origin(),
                equipment.electricRangeKm());
    }

    private String sanitizeText(String input) {
        return input == null ? null : PLAIN_TEXT_POLICY.sanitize(input).trim();
    }
}
