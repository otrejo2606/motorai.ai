package ai.motoria.listing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.dto.CreateListingRequest;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.repository.ListingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A vehicle id seen elsewhere does not let someone else start a listing on that vehicle (security review). */
@ExtendWith(MockitoExtension.class)
class ListingVehicleOwnershipTest {

    @Mock
    ListingRepository listingRepository;

    @Mock
    VehicleRegistryPort vehicleRegistryPort;

    @InjectMocks
    ListingPersistenceService service;

    @Test
    void aSellerWhoDidNotRegisterThePlateShouldNotCreateAListingOnIt() {
        UUID vehicleId = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();
        when(vehicleRegistryPort.findVehicle(vehicleId)).thenReturn(Optional.of(new VehicleSnapshot(
                vehicleId, "CR", "BCD127", "REGISTRY_VERIFIED", false, null, null, List.of())));
        when(vehicleRegistryPort.wasRequestedBy(vehicleId, intruder)).thenReturn(false);
        CreateListingRequest request = mock(CreateListingRequest.class);
        when(request.vehicleId()).thenReturn(vehicleId);

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.persistListing(request, intruder, null));

        assertEquals(ListingErrorCodes.LISTING_VEHICLE_NOT_FOUND, error.getCode());
        verify(listingRepository, never()).persist(any(ai.motoria.listing.domain.Listing.class));
    }
}
