package ai.motoria.inspection.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.BookingRequest;
import ai.motoria.common.port.CertificationSnapshot;
import ai.motoria.common.port.CertificationStatusPort;
import ai.motoria.common.port.ListingInspectionPort;
import ai.motoria.common.port.ListingInspectionSnapshot;
import ai.motoria.common.port.ListingPhotoRef;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.PartnerAppointmentSnapshot;
import ai.motoria.common.port.PartnerSchedulingPort;
import ai.motoria.common.port.PhotoSlotSnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.Roles;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionMode;
import ai.motoria.inspection.domain.InspectionPhoto;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.inspection.domain.OdometerReading;
import ai.motoria.inspection.domain.ReadingSource;
import ai.motoria.inspection.dto.InspectionRequests;
import ai.motoria.inspection.dto.InspectionViews;
import ai.motoria.inspection.event.InspectionEventProducer;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import ai.motoria.inspection.mapper.InspectionMapper;
import ai.motoria.inspection.repository.InspectionPhotoRepository;
import ai.motoria.inspection.repository.InspectionRepository;
import ai.motoria.inspection.repository.OdometerReadingRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Seller side of the certification (base requirement "Solicitud de certificacion", F2 design D1): options with the
 * fee, request in REMOTE or PARTNER mode, appointment at a partner and cancellation.
 */
@ApplicationScoped
public class InspectionRequestService {

    static final String PAYMENT_NOT_AVAILABLE = "PAYMENT_NOT_AVAILABLE";

    static final String SERVICE_PHOTO_SESSION = "PHOTO_SESSION";
    static final String CANCEL_BY_SELLER = "SELLER_CANCELLED";

    @Inject
    InspectionRepository inspectionRepository;

    @Inject
    InspectionPhotoRepository photoRepository;

    @Inject
    OdometerReadingRepository odometerRepository;

    @Inject
    ListingInspectionPort listingInspectionPort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    MediaPort mediaPort;

    @Inject
    PartnerSchedulingPort partnerSchedulingPort;

    @Inject
    CertificationStatusPort certificationStatusPort;

    @Inject
    InspectionEventProducer eventProducer;

    @Inject
    InspectionMapper inspectionMapper;

    @Inject
    ChargePort chargePort;

    @Inject
    InspectionAccess inspectionAccess;

    @Inject
    InspectionSettings settings;

    @Inject
    CurrentUser currentUser;

    @Transactional
    public InspectionViews.Options options(UUID listingId) {
        ListingInspectionSnapshot listing = findOwnListing(listingId);
        Optional<Inspection> active = inspectionRepository.findActiveByListing(listingId);
        List<String> blockers = new ArrayList<>(blockers(listing, active.isPresent()));
        if ((settings.remoteFee().isPresent() || settings.partnerFee().isPresent()) && !chargePort.available()) {
            blockers.add(PAYMENT_NOT_AVAILABLE);
        }
        return new InspectionViews.Options(
                listingId,
                blockers.isEmpty(),
                blockers,
                missingSlots(listing),
                active.map(Inspection::getId).orElse(null),
                settings.remoteFee().map(amount -> new InspectionViews.Fee(amount, settings.currency())).orElse(null),
                settings.partnerFee().map(amount -> new InspectionViews.Fee(amount, settings.currency())).orElse(null),
                settings.validityDays());
    }

    @Audited
    @Transactional
    public InspectionViews.Inspection create(InspectionRequests.CreateInspection request) {
        ListingInspectionSnapshot listing = findOwnListing(request.listingId());
        List<String> blockers = blockers(listing, inspectionRepository.findActiveByListing(listing.listingId()).isPresent());
        if (!blockers.isEmpty()) {
            String code = blockers.get(0);
            if (InspectionErrorCodes.INSPECTION_ALREADY_ACTIVE.equals(code)) {
                throw new InvalidStateException(code, "The listing already has an active inspection");
            }
            throw new BusinessRuleException(code, "The listing cannot be certified now", blockers);
        }
        if (request.mode() == InspectionMode.REMOTE) {
            List<String> missing = missingSlots(listing);
            if (!missing.isEmpty()) {
                throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_PHOTOS_INCOMPLETE,
                        "Required protocol photos are missing", missing);
            }
        }
        Optional<BigDecimal> fee = request.mode() == InspectionMode.REMOTE ? settings.remoteFee() : settings.partnerFee();
        if (fee.isPresent() && (request.acceptedFee() == null || fee.get().compareTo(request.acceptedFee()) != 0)) {
            throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_FEE_MISMATCH, "The accepted fee is not the current fee");
        }
        VehicleSnapshot vehicle = vehicleRegistryPort.findVehicle(listing.vehicleId())
                .orElseThrow(() -> new BusinessRuleException(InspectionErrorCodes.INSPECTION_VEHICLE_NOT_VERIFIED,
                        "The vehicle has no verified registry data"));

        Instant now = Instant.now();
        // add-cobros-motoria: with a fee, nothing is analysed or booked before the charge is paid.
        boolean paid = fee.isPresent();
        if (paid && !chargePort.available()) {
            throw new BusinessRuleException(PAYMENT_NOT_AVAILABLE, "Certification is not available until online payment is enabled");
        }
        Inspection inspection = paid
                ? Inspection.openAwaitingPayment(listing.listingId(), listing.vehicleId(), listing.sellerId(),
                        listing.countryCode(), vehicle.plate(), request.mode(), listing.mileage(), fee.get(),
                        settings.currency(), now)
                : Inspection.open(listing.listingId(), listing.vehicleId(), listing.sellerId(),
                        listing.countryCode(), vehicle.plate(), request.mode(), listing.mileage(), null, null, now);
        inspectionRepository.persist(inspection);
        try {
            inspectionRepository.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(InspectionErrorCodes.INSPECTION_ALREADY_ACTIVE,
                        "The listing already has an active inspection");
            }
            throw exception;
        }
        if (listing.mileage() != null && listing.mileage() >= 0) {
            odometerRepository.persist(OdometerReading.record(inspection, listing.mileage(), ReadingSource.SELLER_DECLARED, now));
        }
        if (paid) {
            ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.INSPECTION, inspection.getId(),
                    inspection.getSellerId(), fee.get(), settings.currency(), "Certificación " + vehicle.plate()));
            inspection.attachCharge(charge.id());
            return view(inspection).withCheckout(charge.checkoutUrl());
        }
        if (request.mode() == InspectionMode.REMOTE) {
            submitRemote(inspection, listing);
        }
        return view(inspection);
    }

    @Transactional
    public PageResponse<InspectionViews.Summary> listMine(UUID listingId, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        PanacheQuery<Inspection> query = inspectionRepository.findBySeller(currentUser.id(), listingId, safePage, safeSize);
        return new PageResponse<>(query.list().stream().map(inspectionMapper::toSummary).toList(), safePage, safeSize,
                query.count());
    }

    /**
     * The seller, an operator of the appointment's partner or the backoffice.
     */
    @Transactional
    public InspectionViews.Inspection get(UUID inspectionId) {
        Inspection inspection = inspectionAccess.find(inspectionId);
        if (!inspectionAccess.isSeller(inspection) && !inspectionAccess.isBackoffice()
                && !currentUser.hasRole(Roles.ADMIN)) {
            if (!currentUser.hasRole(Roles.PARTNER)) {
                throw new ForbiddenOperationException(InspectionErrorCodes.INSPECTION_ACCESS_DENIED,
                        "Access denied to inspection " + inspectionId);
            }
            inspectionAccess.assertOperator(inspection);
        }
        return view(inspection);
    }

    @Audited
    @Transactional
    public InspectionViews.Inspection book(UUID inspectionId, InspectionRequests.BookAppointment request) {
        Inspection inspection = inspectionAccess.findForUpdate(inspectionId);
        inspectionAccess.assertSeller(inspection);
        if (inspection.getMode() != InspectionMode.PARTNER || inspection.getStatus() != InspectionStatus.AWAITING_APPOINTMENT) {
            throw new InvalidStateException(InspectionErrorCodes.INSPECTION_INVALID_STATE,
                    "The inspection is not waiting for an appointment");
        }
        PartnerAppointmentSnapshot appointment = partnerSchedulingPort.book(new BookingRequest(request.partnerId(),
                inspection.getId(), inspection.getSellerId(), inspection.getVehicleId(), request.startsAt(),
                SERVICE_PHOTO_SESSION));
        inspection.schedule(appointment.partnerId(), appointment.id(), appointment.startsAt());
        eventProducer.scheduled(inspection);
        return view(inspection);
    }

    @Audited
    @Transactional
    public InspectionViews.Inspection cancelAppointment(UUID inspectionId) {
        Inspection inspection = inspectionAccess.findForUpdate(inspectionId);
        inspectionAccess.assertSeller(inspection);
        if (inspection.getStatus() != InspectionStatus.SCHEDULED) {
            throw new InvalidStateException(InspectionErrorCodes.INSPECTION_INVALID_STATE, "The inspection has no appointment to cancel");
        }
        partnerSchedulingPort.cancel(inspection.getAppointmentId(), CANCEL_BY_SELLER);
        inspection.unschedule();
        return view(inspection);
    }

    @Audited
    @Transactional
    public InspectionViews.Inspection cancel(UUID inspectionId) {
        Inspection inspection = inspectionAccess.findForUpdate(inspectionId);
        inspectionAccess.assertSeller(inspection);
        if (inspection.getStatus() == InspectionStatus.SCHEDULED) {
            partnerSchedulingPort.cancel(inspection.getAppointmentId(), CANCEL_BY_SELLER);
        }
        try {
            inspection.cancel();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(InspectionErrorCodes.INSPECTION_INVALID_STATE, exception.getMessage());
        }
        return view(inspection);
    }

    /** Copies the listing's protocol photos into a REMOTE inspection and starts the analysis. */
    void submitRemote(Inspection inspection, ListingInspectionSnapshot listing) {
        for (ListingPhotoRef photo : listing.photos()) {
            photoRepository.persist(InspectionPhoto.fromListing(inspection.getId(), inspection.getVehicleId(),
                    photo.slot(), photo.mediaId()));
        }
        eventProducer.photosSubmitted(inspection);
    }

    InspectionViews.Inspection view(Inspection inspection) {
        PartnerAppointmentSnapshot appointment = inspection.getAppointmentId() == null ? null
                : partnerSchedulingPort.findAppointment(inspection.getAppointmentId()).orElse(null);
        CertificationSnapshot certification = certificationStatusPort.findByInspection(inspection.getId()).orElse(null);
        return inspectionMapper.toView(inspection, appointment, certification);
    }

    private ListingInspectionSnapshot findOwnListing(UUID listingId) {
        ListingInspectionSnapshot listing = listingInspectionPort.findForInspection(listingId)
                .orElseThrow(() -> new NotFoundException(InspectionErrorCodes.INSPECTION_LISTING_NOT_FOUND, "Listing not found"));
        boolean owner = currentUser.optionalId().map(id -> id.equals(listing.sellerId())).orElse(false);
        if (!owner && !currentUser.hasRole(Roles.ADMIN)) {
            throw new ForbiddenOperationException(InspectionErrorCodes.INSPECTION_ACCESS_DENIED, "Access denied to listing");
        }
        return listing;
    }

    private List<String> blockers(ListingInspectionSnapshot listing, boolean activeInspection) {
        List<String> blockers = new ArrayList<>();
        if (activeInspection) {
            blockers.add(InspectionErrorCodes.INSPECTION_ALREADY_ACTIVE);
        }
        if (!listing.isActive()) {
            blockers.add(InspectionErrorCodes.INSPECTION_LISTING_NOT_ACTIVE);
        }
        if (!listing.isCar()) {
            blockers.add(InspectionErrorCodes.INSPECTION_CATEGORY_NOT_SUPPORTED);
        }
        boolean verified = vehicleRegistryPort.findVehicle(listing.vehicleId())
                .map(VehicleSnapshot::isRegistryVerified)
                .orElse(false);
        if (!verified) {
            blockers.add(InspectionErrorCodes.INSPECTION_VEHICLE_NOT_VERIFIED);
        }
        return blockers;
    }

    private List<String> missingSlots(ListingInspectionSnapshot listing) {
        Set<String> present = listing.photos().stream().map(ListingPhotoRef::slot).collect(Collectors.toSet());
        return mediaPort.photoProtocol(listing.countryCode()).stream()
                .filter(PhotoSlotSnapshot::required)
                .map(PhotoSlotSnapshot::code)
                .filter(code -> !present.contains(code))
                .toList();
    }
}
