package ai.motoria.vehicle.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.vehicle.domain.OwnershipPolicy;
import ai.motoria.vehicle.domain.Vehicle;
import ai.motoria.vehicle.domain.VehicleAttributeKey;
import ai.motoria.vehicle.domain.VehicleStatus;
import ai.motoria.vehicle.dto.FeeResponse;
import ai.motoria.vehicle.dto.RegisterVehicleRequest;
import ai.motoria.vehicle.dto.VehicleResponse;
import ai.motoria.vehicle.event.VehicleEventProducer;
import ai.motoria.vehicle.exception.VehicleErrorCodes;
import ai.motoria.vehicle.mapper.VehicleMapper;
import ai.motoria.vehicle.repository.RegistryRequestRepository;
import ai.motoria.vehicle.repository.VehicleClaimRepository;
import ai.motoria.vehicle.repository.VehicleRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Seller flow (design D1 steps 2 and 3): register or reuse a vehicle by plate and attach the registry document.
 */
@ApplicationScoped
public class VehicleService {

    static final String REGISTRY_DOCUMENT_KIND = "REGISTRY_DOCUMENT";

    /** LEVEL_2: identity document checked with liveness; below it the identity number is only declared. */
    public static final int VERIFIED_IDENTITY_RANK = 2;

    @Inject
    VehicleRepository vehicleRepository;

    @Inject
    ai.motoria.common.port.ChargePort chargePort;

    @Inject
    VehicleCreator vehicleCreator;

    @Inject
    RegistryRequestRepository registryRequestRepository;

    @Inject
    PlateNormalizer plateNormalizer;

    @Inject
    VehicleRegistrySettings settings;

    @Inject
    VehicleEventProducer vehicleEventProducer;

    @Inject
    VehicleMapper vehicleMapper;

    @Inject
    MediaPort mediaPort;

    @Inject
    UserIdentityPort userIdentityPort;

    @Inject
    CurrentUser currentUser;

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    VehicleClaimRepository vehicleClaimRepository;

    /**
     * Returns the existing vehicle for the country and plate, or creates it in REGISTRY_PENDING, and records the claim
     * of the caller (P1/R1). The vehicle is shared: registering a plate never takes it from whoever registered it
     * before, and the answer is the minimal view unless the caller may see its registry data.
     */
    @Audited
    @Transactional
    public VehicleResponse register(RegisterVehicleRequest request) {
        String country = request.countryCode().toUpperCase(Locale.ROOT);
        if (!plateNormalizer.isSupported(country)) {
            throw new InvalidRequestException(VehicleErrorCodes.VEHICLE_COUNTRY_UNSUPPORTED, "Country not supported");
        }
        String plate = plateNormalizer.normalize(country, request.plate())
                .orElseThrow(() -> new InvalidRequestException(VehicleErrorCodes.VEHICLE_PLATE_INVALID,
                        "The plate does not match the format of the country"));
        Vehicle vehicle = vehicleRepository.findByCountryAndPlate(country, plate)
                .orElseGet(() -> createOrLoad(country, plate));
        vehicleClaimRepository.claim(vehicle.getId(), currentUser.id(), Instant.now());
        return toCallerResponse(vehicle);
    }

    /**
     * Creates the vehicle in its own transaction; if a concurrent request created the same plate first, re-reads it.
     */
    Vehicle createOrLoad(String country, String plate) {
        try {
            UUID createdId = vehicleCreator.create(country, plate, currentUser.id());
            return vehicleRepository.findByIdOptional(createdId)
                    .orElseThrow(this::concurrentCreationFailed);
        } catch (PersistenceException exception) {
            if (!UniqueViolations.isUniqueViolation(exception)) {
                throw exception;
            }
            return vehicleRepository.findByCountryAndPlate(country, plate)
                    .orElseThrow(this::concurrentCreationFailed);
        }
    }

    private InvalidStateException concurrentCreationFailed() {
        return new InvalidStateException(VehicleErrorCodes.VEHICLE_CONCURRENT_CREATION,
                "The vehicle could not be created; try again");
    }

    /** Internal read (registry checks of the listing and the analyst); never exposed to a caller as is. */
    @Transactional
    public VehicleResponse get(UUID vehicleId) {
        return toResponse(findVehicle(vehicleId));
    }

    /**
     * Read of the caller: only a claimant of the plate, a seller with a live listing of it, or the backoffice. Anyone
     * else gets 404, as if the vehicle did not exist (the plate and the registry data are private). A claimant who may
     * not see the registry data gets the minimal view ({@link #canSeeRegistryData(Vehicle)}).
     */
    @Transactional
    public VehicleResponse getForCaller(UUID vehicleId) {
        return toCallerResponse(findAccessible(vehicleId));
    }

    /** Same check as {@link #findAccessible(UUID)}, in its own read transaction. */
    @Transactional
    public void requireAccess(UUID vehicleId) {
        findAccessible(vehicleId);
    }

    /**
     * Access check of the registry lookup of a claimant. Returns true when fresh registry data that is not the caller's
     * must not be reused for them: their own lookup queries the registry again (with the usual quotas).
     */
    @Transactional
    public boolean requireAccessForLookup(UUID vehicleId) {
        Vehicle vehicle = findAccessible(vehicleId);
        return !currentUser.isBackoffice() && !ownsRegistryData(vehicle, currentUser.id());
    }

    /**
     * @throws NotFoundException VEHICLE_NOT_FOUND when the vehicle does not exist or the caller cannot see it
     */
    public Vehicle findAccessible(UUID vehicleId) {
        Vehicle vehicle = findVehicle(vehicleId);
        if (!canAccess(vehicle)) {
            throw new NotFoundException(VehicleErrorCodes.VEHICLE_NOT_FOUND, "Vehicle not found");
        }
        return vehicle;
    }

    /** Claimant of the plate, seller with a live listing of the vehicle, or backoffice. */
    boolean canAccess(Vehicle vehicle) {
        if (currentUser.isBackoffice()) {
            return true;
        }
        UUID callerId = currentUser.optionalId().orElse(null);
        if (callerId == null) {
            return false;
        }
        return vehicleClaimRepository.hasClaim(vehicle.getId(), callerId)
                || listingSalePort.sellsVehicle(vehicle.getId(), callerId);
    }

    /**
     * Full registry data (attributes, encumbrances, ownership, registry dates) only for the backoffice, a seller with a
     * listing of the vehicle past the draft (sent, published, paused or sold), or a claimant (or draft seller) whose own
     * document or lookup produced the current data or whose verified identity matches the registry owner.
     */
    boolean canSeeRegistryData(Vehicle vehicle) {
        if (currentUser.isBackoffice()) {
            return true;
        }
        UUID callerId = currentUser.optionalId().orElse(null);
        if (callerId == null) {
            return false;
        }
        // A draft listing alone does not open the data: only one past the draft (it went through the registry check).
        if (listingSalePort.sellsVehicleBeyondDraft(vehicle.getId(), callerId)) {
            return true;
        }
        boolean claimantOrSeller = vehicleClaimRepository.hasClaim(vehicle.getId(), callerId)
                || listingSalePort.sellsVehicle(vehicle.getId(), callerId);
        return claimantOrSeller && ownsRegistryData(vehicle, callerId);
    }

    /**
     * The current registry data is the caller's: produced by their own document or lookup, or naming them as owner
     * (verified identity). Otherwise their lookup queries the registry again and their document may replace fresh data.
     */
    public boolean ownsRegistryData(Vehicle vehicle, UUID callerId) {
        if (callerId == null) {
            return false;
        }
        return callerId.equals(vehicle.getRegistryDataBy())
                || verifiedOwnerMatch(vehicle, callerId) == OwnershipMatch.MATCH;
    }

    /**
     * The vehicle goes to REGISTRY_IN_REVIEW and the extraction runs in the background (vehicle.registry.requested).
     * Any claimant may bring their own document, unless another user's document or lookup is waiting for the analyst
     * (VEHICLE_REGISTRY_REVIEW_IN_PROGRESS, retry when the review ends).
     */
    @Audited
    @Transactional
    public VehicleResponse attachRegistryDocument(UUID vehicleId, UUID mediaId) {
        UUID callerId = currentUser.id();
        Vehicle vehicle = findAccessible(vehicleId);
        requireNoReviewOfOthers(vehicle, callerId);
        requireRegistryDocument(mediaId, callerId);
        boolean replaceFresh = !currentUser.isBackoffice() && !ownsRegistryData(vehicle, callerId);
        attach(vehicle, mediaId, callerId, replaceFresh);
        return toCallerResponse(vehicle);
    }

    /**
     * @throws InvalidStateException VEHICLE_REGISTRY_REVIEW_IN_PROGRESS when someone else's registry data is in review
     */
    public void requireNoReviewOfOthers(Vehicle vehicle, UUID callerId) {
        if (vehicle.getStatus() == VehicleStatus.REGISTRY_IN_REVIEW && !vehicle.getRequestedBy().equals(callerId)) {
            throw new InvalidStateException(VehicleErrorCodes.VEHICLE_REGISTRY_REVIEW_IN_PROGRESS,
                    "Another registry document of this vehicle is being reviewed; try again later");
        }
    }

    public void attach(Vehicle vehicle, UUID mediaId, UUID requester) {
        attach(vehicle, mediaId, requester, false);
    }

    void attach(Vehicle vehicle, UUID mediaId, UUID requester, boolean replaceFresh) {
        try {
            vehicle.attachRegistryDocument(mediaId, requester, Instant.now(), settings.documentMaxAge(),
                    settings.agreementMaxAge(), replaceFresh);
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(VehicleErrorCodes.VEHICLE_INVALID_STATE,
                    "The vehicle cannot receive a registry document now");
        }
        vehicleEventProducer.registryRequested(vehicle);
    }

    /**
     * The document must be a confirmed registry PDF uploaded by the caller.
     */
    public void requireRegistryDocument(UUID mediaId, UUID ownerId) {
        MediaSnapshot media = mediaPort.findMedia(mediaId)
                .orElseThrow(() -> new BusinessRuleException(VehicleErrorCodes.VEHICLE_DOCUMENT_INVALID, "Unknown document"));
        boolean valid = media.ownerId().equals(ownerId)
                && REGISTRY_DOCUMENT_KIND.equals(media.kind())
                && media.isConfirmed();
        if (!valid) {
            throw new BusinessRuleException(VehicleErrorCodes.VEHICLE_DOCUMENT_INVALID,
                    "The document must be a confirmed registry PDF uploaded by the caller");
        }
    }

    public Vehicle findVehicle(UUID vehicleId) {
        return vehicleRepository.findByIdOptional(vehicleId)
                .orElseThrow(() -> new NotFoundException(VehicleErrorCodes.VEHICLE_NOT_FOUND, "Vehicle not found"));
    }

    /** Full view (internal reads and callers who may see the registry data). */
    public VehicleResponse toResponse(Vehicle vehicle) {
        return vehicleMapper.toResponse(vehicle, fee(), registryRequestRepository.existsOpen(vehicle.getId()),
                ownerMatch(vehicle));
    }

    /** Full view when the caller may see the registry data, minimal view otherwise (P1/R1). */
    public VehicleResponse toCallerResponse(Vehicle vehicle) {
        if (canSeeRegistryData(vehicle)) {
            return toResponse(vehicle);
        }
        return vehicleMapper.toMinimalResponse(vehicle, fee(), registryRequestRepository.existsOpen(vehicle.getId()));
    }

    private FeeResponse fee() {
        // add-cobros-motoria: the paid option is offered only when it can be charged.
        return settings.registryRequestFee()
                .filter(amount -> chargePort.available())
                .map(amount -> new FeeResponse(amount, settings.registryRequestCurrency()))
                .orElse(null);
    }

    /**
     * Whether the caller is the registry owner, only for a claimant or seller of the vehicle with a verified identity
     * (a number typed in the profile proves nothing and would make this an oracle of who owns a plate). UNKNOWN
     * otherwise. Only shown in the full view.
     */
    OwnershipMatch ownerMatch(Vehicle vehicle) {
        UUID callerId = currentUser.optionalId().orElse(null);
        if (callerId == null || !(vehicleClaimRepository.hasClaim(vehicle.getId(), callerId)
                || listingSalePort.sellsVehicle(vehicle.getId(), callerId))) {
            return OwnershipMatch.UNKNOWN;
        }
        return verifiedOwnerMatch(vehicle, callerId);
    }

    private OwnershipMatch verifiedOwnerMatch(Vehicle vehicle, UUID callerId) {
        String callerHash = userIdentityPort.findIdentity(callerId)
                .filter(identity -> identity.identityRank() >= VERIFIED_IDENTITY_RANK)
                .map(UserIdentitySnapshot::idNumberHash)
                .orElse(null);
        String ownerHash = vehicle.attributeValue(VehicleAttributeKey.OWNER_ID_HASH).orElse(null);
        return OwnershipPolicy.compare(ownerHash, callerHash);
    }
}
