package ai.motoria.listing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.dto.CreateListingRequest;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.repository.ListingRepository;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.Transmission;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A vehicle id seen elsewhere does not let someone else start a listing on that vehicle (security review); a claimant
 * of the plate (registered it themselves, V107) may, even when someone else registered it first or sold it before.
 */
@ExtendWith(MockitoExtension.class)
class ListingVehicleOwnershipTest {

    @Mock
    ListingRepository listingRepository;

    @Mock
    VehicleRegistryPort vehicleRegistryPort;

    @Mock
    ListingCatalogService listingCatalogService;

    @Mock
    ai.motoria.listing.event.ListingEventProducer listingEventProducer;

    @Mock
    ai.motoria.listing.mapper.ListingMapper listingMapper;

    @InjectMocks
    ListingPersistenceService service;

    @Test
    void aSellerWhoDidNotRegisterThePlateShouldNotCreateAListingOnIt() {
        UUID vehicleId = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();
        when(vehicleRegistryPort.findVehicle(vehicleId)).thenReturn(Optional.of(new VehicleSnapshot(
                vehicleId, "CR", "BCD127", "REGISTRY_VERIFIED", false, null, null, List.of())));
        when(vehicleRegistryPort.isClaimedBy(vehicleId, intruder)).thenReturn(false);
        CreateListingRequest request = mock(CreateListingRequest.class);
        when(request.vehicleId()).thenReturn(vehicleId);

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.persistListing(request, intruder, null));

        assertEquals(ListingErrorCodes.LISTING_VEHICLE_NOT_FOUND, error.getCode());
        verify(listingRepository, never()).persist(any(ai.motoria.listing.domain.Listing.class));
    }

    @Test
    void theNextOwnerOfASoldCarShouldPublishItWithTheirOwnClaim() {
        UUID vehicleId = UUID.randomUUID();
        UUID nextOwner = UUID.randomUUID();
        when(vehicleRegistryPort.findVehicle(vehicleId)).thenReturn(Optional.of(new VehicleSnapshot(
                vehicleId, "CR", "BCD127", "REGISTRY_VERIFIED", false, null, null, List.of())));
        // The former owner's listing is SOLD: it is not active, and it is theirs, not the next owner's.
        when(vehicleRegistryPort.isClaimedBy(vehicleId, nextOwner)).thenReturn(true);
        when(listingRepository.listActiveBySellerAndVehicle(nextOwner, vehicleId)).thenReturn(List.of());
        CreateListingRequest request = new CreateListingRequest(vehicleId, new BigDecimal("9000000"), "CRC", 50000,
                Province.SAN_JOSE, Transmission.MANUAL, null, false, "Carro", null, null, null, null, null, null);

        service.persistListing(request, nextOwner, null);

        ArgumentCaptor<Listing> created = ArgumentCaptor.forClass(Listing.class);
        verify(listingRepository).persistAndFlush(created.capture());
        assertEquals(nextOwner, created.getValue().getSellerId());
        assertEquals(vehicleId, created.getValue().getVehicleId());
    }

    @Test
    void theDraftIsPrefilledFromTheRegistryOnlyWhenTheDataIsTheSellers() {
        UUID vehicleId = UUID.randomUUID();
        UUID seller = UUID.randomUUID();
        when(vehicleRegistryPort.findVehicle(vehicleId)).thenReturn(Optional.of(new VehicleSnapshot(
                vehicleId, "CR", "BCD128", "REGISTRY_VERIFIED", false, null, null, List.of(
                        new ai.motoria.common.port.VehicleAttributeSnapshot("BRAND", "Toyota", "REGISTRY_AGREEMENT", true),
                        new ai.motoria.common.port.VehicleAttributeSnapshot("MODEL", "Corolla", "REGISTRY_AGREEMENT", true),
                        new ai.motoria.common.port.VehicleAttributeSnapshot("YEAR", "2019", "REGISTRY_AGREEMENT", true)))));
        when(vehicleRegistryPort.isClaimedBy(vehicleId, seller)).thenReturn(true);
        when(listingRepository.listActiveBySellerAndVehicle(seller, vehicleId)).thenReturn(List.of());
        CreateListingRequest request = new CreateListingRequest(vehicleId, new BigDecimal("9000000"), "CRC", 50000,
                Province.SAN_JOSE, Transmission.MANUAL, null, false, "Carro", null, null, null, null, null, null);
        ArgumentCaptor<Listing> created = ArgumentCaptor.forClass(Listing.class);

        // Someone else's registry data: nothing is copied into the draft and the answer carries no registry data.
        when(vehicleRegistryPort.ownsRegistryData(vehicleId, seller)).thenReturn(false);
        service.persistListing(request, seller, null);
        verify(listingRepository).persistAndFlush(created.capture());
        assertNull(created.getValue().getBrand());
        assertEquals(ai.motoria.listing.domain.TrustLevel.NONE, created.getValue().getTrustLevel());
        ArgumentCaptor<VehicleSnapshot> shown = ArgumentCaptor.forClass(VehicleSnapshot.class);
        verify(listingMapper).toResponse(any(Listing.class), shown.capture(), org.mockito.ArgumentMatchers.eq(true));
        assertFalse(shown.getValue().registryDataVisible());
        assertTrue(shown.getValue().attributes().isEmpty());

        // Their own lookup produced the data: the draft is prefilled.
        org.mockito.Mockito.clearInvocations(listingRepository);
        when(vehicleRegistryPort.ownsRegistryData(vehicleId, seller)).thenReturn(true);
        service.persistListing(request, seller, null);
        verify(listingRepository).persistAndFlush(created.capture());
        assertEquals("Toyota", created.getValue().getBrand());
        assertEquals(2019, created.getValue().getModelYear());
    }
}
