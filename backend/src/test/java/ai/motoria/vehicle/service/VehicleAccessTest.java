package ai.motoria.vehicle.service;

import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.vehicle.domain.ReviewReason;
import ai.motoria.vehicle.domain.Vehicle;
import ai.motoria.vehicle.domain.VehicleAttributeKey;
import ai.motoria.vehicle.domain.VehicleStatus;
import ai.motoria.vehicle.dto.RegisterVehicleRequest;
import ai.motoria.vehicle.dto.VehicleResponse;
import ai.motoria.vehicle.event.VehicleEventProducer;
import ai.motoria.vehicle.exception.VehicleErrorCodes;
import ai.motoria.vehicle.mapper.VehicleMapperImpl;
import ai.motoria.vehicle.repository.RegistryRequestRepository;
import ai.motoria.vehicle.repository.VehicleClaimRepository;
import ai.motoria.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Shared vehicle with one claim per user (P1/R1). Registering a plate never takes the vehicle from anyone; a claim
 * alone shows the minimal view; the registry data is only for the backoffice, a seller with a listing of the vehicle,
 * or a claimant who produced the current data or whose verified identity matches the registry owner. Anyone without a
 * claim gets 404.
 */
class VehicleAccessTest {

    private static final String OWNER_HASH = "owner-hash";

    private final VehicleRepository vehicleRepository = mock(VehicleRepository.class);
    private final ListingSalePort listingSalePort = mock(ListingSalePort.class);
    private final UserIdentityPort userIdentityPort = mock(UserIdentityPort.class);
    private final MediaPort mediaPort = mock(MediaPort.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final Set<String> claims = new HashSet<>();
    private final UUID creator = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();
    private final UUID seller = UUID.randomUUID();
    private final UUID draftSeller = UUID.randomUUID();
    private final UUID realOwner = UUID.randomUUID();
    private VehicleService service;
    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        service = new VehicleService();
        service.vehicleRepository = vehicleRepository;
        service.listingSalePort = listingSalePort;
        service.userIdentityPort = userIdentityPort;
        service.currentUser = currentUser;
        service.mediaPort = mediaPort;
        service.vehicleEventProducer = mock(VehicleEventProducer.class);
        service.chargePort = mock(ChargePort.class);
        service.registryRequestRepository = mock(RegistryRequestRepository.class);
        service.vehicleMapper = new VehicleMapperImpl();
        service.plateNormalizer = PlateNormalizer.of(Map.of("CR", "([0-9]{1,6}|[A-Z]{1,3}[0-9]{1,6})"));
        service.settings = new VehicleRegistrySettings();
        service.settings.registryRequestFee = Optional.empty();
        service.settings.documentMaxAge = Duration.ofDays(30);
        service.vehicleClaimRepository = new VehicleClaimRepository() {
            @Override
            public void claim(UUID vehicleId, UUID userId, Instant now) {
                claims.add(vehicleId + "/" + userId);
            }

            @Override
            public boolean hasClaim(UUID vehicleId, UUID userId) {
                return claims.contains(vehicleId + "/" + userId);
            }
        };

        // The creator looked the plate up: the current registry data is theirs, verified and fresh.
        vehicle = Vehicle.register("CR", "BCD123", creator);
        vehicle.applyAgreementLookup(Map.of(VehicleAttributeKey.OWNER_ID_HASH, OWNER_HASH,
                        VehicleAttributeKey.BRAND, "Toyota"), true, "1000000", creator,
                ReviewReason.AGREEMENT_REVIEW, Instant.now());
        vehicle.approve(Instant.now());
        claims.add(vehicle.getId() + "/" + creator);
        when(vehicleRepository.findByIdOptional(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.findByCountryAndPlate("CR", "BCD123")).thenReturn(Optional.of(vehicle));
        when(listingSalePort.sellsVehicle(any(), any())).thenReturn(false);
        when(listingSalePort.sellsVehicle(vehicle.getId(), seller)).thenReturn(true);
        when(listingSalePort.sellsVehicleBeyondDraft(vehicle.getId(), seller)).thenReturn(true);
        when(listingSalePort.sellsVehicle(vehicle.getId(), draftSeller)).thenReturn(true);
    }

    @Test
    void strangerWithoutClaimShouldNotSeeTheVehicle() {
        caller(stranger, false);

        assertThrows(NotFoundException.class, () -> service.getForCaller(vehicle.getId()));
        assertThrows(NotFoundException.class, () -> service.requireAccess(vehicle.getId()));
        assertThrows(NotFoundException.class, () -> service.attachRegistryDocument(vehicle.getId(), UUID.randomUUID()));
    }

    @Test
    void anonymousShouldNotSeeTheVehicle() {
        when(currentUser.optionalId()).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.getForCaller(vehicle.getId()));
    }

    @Test
    void registeringAnExistingPlateShouldGiveAThirdPartyOnlyTheMinimalView() {
        caller(stranger, false);
        identity(stranger, 2, "someone-else");

        VehicleResponse response = service.register(new RegisterVehicleRequest("CR", "BCD-123"));

        assertEquals(vehicle.getId(), response.id());
        assertEquals("BCD123", response.plate());
        assertEquals(VehicleStatus.REGISTRY_VERIFIED, response.status());
        assertFalse(response.registryDataVisible());
        assertTrue(response.attributes().isEmpty());
        assertTrue(response.encumbrances().isEmpty());
        assertNull(response.ownerMatch());
        assertNull(response.registryCheckedAt());
        assertFalse(response.transferBlocked());
        // Same minimal view on later reads.
        assertFalse(service.getForCaller(vehicle.getId()).registryDataVisible());
    }

    @Test
    void registeringAPlateShouldNotTakeItFromWhoRegisteredItFirst() {
        caller(stranger, false);
        service.register(new RegisterVehicleRequest("CR", "BCD123"));

        assertEquals(creator, vehicle.getRequestedBy());
        assertEquals(creator, vehicle.getRegistryDataBy());
        caller(creator, false);
        VehicleResponse response = service.getForCaller(vehicle.getId());
        assertTrue(response.registryDataVisible());
        assertEquals(1, response.encumbrances().size());
    }

    @Test
    void whoProducedTheDataSellerAndBackofficeShouldSeeTheRegistryData() {
        caller(creator, false);
        assertTrue(service.getForCaller(vehicle.getId()).registryDataVisible());

        caller(seller, false);
        assertTrue(service.getForCaller(vehicle.getId()).registryDataVisible());

        caller(stranger, true);
        assertTrue(service.getForCaller(vehicle.getId()).registryDataVisible());
    }

    @Test
    void aDraftListingAloneShouldNotOpenTheRegistryData() {
        caller(draftSeller, false);
        claims.add(vehicle.getId() + "/" + draftSeller);

        VehicleResponse response = service.getForCaller(vehicle.getId());

        assertFalse(response.registryDataVisible());
        assertTrue(response.attributes().isEmpty());
        assertTrue(response.encumbrances().isEmpty());
    }

    @Test
    void aDraftSellerWhoseOwnLookupProducedTheDataShouldSeeIt() {
        caller(draftSeller, false);
        claims.add(vehicle.getId() + "/" + draftSeller);
        // The demo flow: plate, claim, draft, then their own registry lookup (stub) makes the data theirs.
        vehicle.applyAgreementLookup(Map.of(VehicleAttributeKey.OWNER_ID_HASH, OWNER_HASH,
                        VehicleAttributeKey.BRAND, "Toyota"), false, null, draftSeller,
                ReviewReason.AGREEMENT_REVIEW, Instant.now());
        vehicle.approve(Instant.now());

        assertTrue(service.getForCaller(vehicle.getId()).registryDataVisible());
    }

    @Test
    void aVerifiedOwnerWithAClaimShouldSeeTheRegistryData() {
        caller(realOwner, false);
        identity(realOwner, 2, OWNER_HASH);

        VehicleResponse response = service.register(new RegisterVehicleRequest("CR", "BCD123"));

        assertTrue(response.registryDataVisible());
        assertEquals(OwnershipMatch.MATCH, response.ownerMatch());
        assertEquals("Toyota", response.attributes().get(0).value());
    }

    @Test
    void aDeclaredIdentityShouldNotUnlockTheRegistryData() {
        caller(realOwner, false);
        identity(realOwner, 1, OWNER_HASH);

        assertFalse(service.register(new RegisterVehicleRequest("CR", "BCD123")).registryDataVisible());
    }

    @Test
    void ownershipShouldOnlyBeAnsweredToAVerifiedClaimantOrSeller() {
        caller(seller, false);
        identity(seller, 2, OWNER_HASH);
        assertEquals(OwnershipMatch.MATCH, service.getForCaller(vehicle.getId()).ownerMatch());

        identity(seller, 1, OWNER_HASH);
        assertEquals(OwnershipMatch.UNKNOWN, service.getForCaller(vehicle.getId()).ownerMatch());

        caller(creator, false);
        identity(creator, 3, "other-hash");
        assertEquals(OwnershipMatch.MISMATCH, service.getForCaller(vehicle.getId()).ownerMatch());
    }

    @Test
    void aClaimantShouldBringTheirOwnDocumentAndThenSeeTheirData() {
        caller(stranger, false);
        service.register(new RegisterVehicleRequest("CR", "BCD123"));
        UUID document = UUID.randomUUID();
        when(mediaPort.findMedia(document)).thenReturn(Optional.of(registryPdf(document, stranger)));

        // Fresh verified data of someone else does not keep the claimant from bringing their own document.
        service.attachRegistryDocument(vehicle.getId(), document);
        assertEquals(VehicleStatus.REGISTRY_IN_REVIEW, vehicle.getStatus());
        assertEquals(stranger, vehicle.getRequestedBy());

        // While their document waits for the analyst, the creator cannot replace it: clear, retryable error.
        caller(creator, false);
        UUID other = UUID.randomUUID();
        when(mediaPort.findMedia(other)).thenReturn(Optional.of(registryPdf(other, creator)));
        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> service.attachRegistryDocument(vehicle.getId(), other));
        assertEquals(VehicleErrorCodes.VEHICLE_REGISTRY_REVIEW_IN_PROGRESS, error.getCode());

        // Once the values of their document are read, the data is theirs.
        vehicle.applyExtraction(UUID.randomUUID(), java.util.List.of(), java.util.List.of(), null,
                ReviewReason.LOW_CONFIDENCE, Instant.now());
        assertEquals(stranger, vehicle.getRegistryDataBy());
        caller(stranger, false);
        assertTrue(service.getForCaller(vehicle.getId()).registryDataVisible());
        caller(creator, false);
        assertFalse(service.getForCaller(vehicle.getId()).registryDataVisible());
    }

    @Test
    void whoProducedFreshDataShouldNotReplaceItWithAnotherDocument() {
        caller(creator, false);
        UUID document = UUID.randomUUID();
        when(mediaPort.findMedia(document)).thenReturn(Optional.of(registryPdf(document, creator)));

        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> service.attachRegistryDocument(vehicle.getId(), document));
        assertEquals(VehicleErrorCodes.VEHICLE_INVALID_STATE, error.getCode());
    }

    @Test
    void theLookupShouldQueryAgainOnlyWhenTheDataIsNotTheCallers() {
        caller(creator, false);
        assertFalse(service.requireAccessForLookup(vehicle.getId()));

        caller(stranger, false);
        assertThrows(NotFoundException.class, () -> service.requireAccessForLookup(vehicle.getId()));
        service.register(new RegisterVehicleRequest("CR", "BCD123"));
        assertTrue(service.requireAccessForLookup(vehicle.getId()));
    }

    private MediaSnapshot registryPdf(UUID mediaId, UUID owner) {
        return new MediaSnapshot(mediaId, owner, VehicleService.REGISTRY_DOCUMENT_KIND, null,
                MediaSnapshot.STATUS_CONFIRMED, "application/pdf", null, null, null);
    }

    private void caller(UUID userId, boolean backoffice) {
        when(currentUser.optionalId()).thenReturn(Optional.of(userId));
        when(currentUser.id()).thenReturn(userId);
        when(currentUser.isBackoffice()).thenReturn(backoffice);
    }

    private void identity(UUID userId, int rank, String hash) {
        when(userIdentityPort.findIdentity(userId)).thenReturn(Optional.of(new UserIdentitySnapshot(userId, rank, hash,
                "CR")));
    }
}
