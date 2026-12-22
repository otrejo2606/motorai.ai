package ai.motoria.vehicle.service;

import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.vehicle.domain.ReviewReason;
import ai.motoria.vehicle.domain.Vehicle;
import ai.motoria.vehicle.domain.VehicleAttributeKey;
import ai.motoria.vehicle.mapper.VehicleMapperImpl;
import ai.motoria.vehicle.repository.RegistryRequestRepository;
import ai.motoria.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The vehicle record (plate, registry data, ownership) is only for who registered it, a seller with a live listing of
 * it, or the backoffice; anyone else gets 404. The ownership answer is only for a seller with a verified identity.
 */
class VehicleAccessTest {

    private static final String OWNER_HASH = "owner-hash";

    private final VehicleRepository vehicleRepository = mock(VehicleRepository.class);
    private final ListingSalePort listingSalePort = mock(ListingSalePort.class);
    private final UserIdentityPort userIdentityPort = mock(UserIdentityPort.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID creator = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();
    private final UUID seller = UUID.randomUUID();
    private VehicleService service;
    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        service = new VehicleService();
        service.vehicleRepository = vehicleRepository;
        service.listingSalePort = listingSalePort;
        service.userIdentityPort = userIdentityPort;
        service.currentUser = currentUser;
        service.chargePort = mock(ChargePort.class);
        service.registryRequestRepository = mock(RegistryRequestRepository.class);
        service.vehicleMapper = new VehicleMapperImpl();
        service.settings = new VehicleRegistrySettings();
        service.settings.registryRequestFee = Optional.empty();

        vehicle = Vehicle.register("CR", "BCD123", creator);
        vehicle.applyAgreementLookup(Map.of(VehicleAttributeKey.OWNER_ID_HASH, OWNER_HASH), false, null, creator,
                ReviewReason.AGREEMENT_REVIEW, Instant.now());
        when(vehicleRepository.findByIdOptional(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(listingSalePort.sellsVehicle(any(), any())).thenReturn(false);
        when(listingSalePort.sellsVehicle(vehicle.getId(), seller)).thenReturn(true);
    }

    @Test
    void strangerShouldNotSeeTheVehicle() {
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
    void creatorSellerAndBackofficeShouldSeeTheVehicle() {
        caller(creator, false);
        assertEquals("BCD123", service.getForCaller(vehicle.getId()).plate());

        caller(seller, false);
        assertEquals("BCD123", service.getForCaller(vehicle.getId()).plate());

        caller(stranger, true);
        assertEquals("BCD123", service.getForCaller(vehicle.getId()).plate());
    }

    @Test
    void ownershipShouldOnlyBeAnsweredToAVerifiedSeller() {
        caller(seller, false);
        identity(seller, 2, OWNER_HASH);
        assertEquals(OwnershipMatch.MATCH, service.getForCaller(vehicle.getId()).ownerMatch());

        identity(seller, 1, OWNER_HASH);
        assertEquals(OwnershipMatch.UNKNOWN, service.getForCaller(vehicle.getId()).ownerMatch());

        // The creator without a listing of the vehicle gets no answer, even verified.
        caller(creator, false);
        identity(creator, 3, OWNER_HASH);
        assertEquals(OwnershipMatch.UNKNOWN, service.getForCaller(vehicle.getId()).ownerMatch());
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
