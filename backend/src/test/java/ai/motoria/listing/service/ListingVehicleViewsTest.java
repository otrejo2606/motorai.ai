package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.VehicleAttributeSnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.dto.ListingVehicleResponse;
import ai.motoria.listing.mapper.ListingMapperImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Security re-check (R1): the owner of a DRAFT listing does not get registry attributes, encumbrances nor the registry
 * date of the vehicle unless that data is theirs; past the draft, and for the backoffice, the vehicle is complete.
 */
class ListingVehicleViewsTest {

    private final VehicleRegistryPort port = mock(VehicleRegistryPort.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID seller = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private ListingVehicleViews views;
    private Listing listing;

    @BeforeEach
    void setUp() {
        views = new ListingVehicleViews();
        views.vehicleRegistryPort = port;
        views.currentUser = currentUser;
        listing = Listing.create(seller, vehicleId, "CR", ListingCategory.CAR, "Carro", "d", BigDecimal.TEN, "CRC", 1000);
        when(port.findVehicle(vehicleId)).thenReturn(Optional.of(new VehicleSnapshot(vehicleId, "CR", "BCD123",
                VehicleSnapshot.STATUS_VERIFIED, true, "PLEDGE", Instant.now(),
                List.of(new VehicleAttributeSnapshot("BRAND", "Toyota", "REGISTRY_AGREEMENT", true),
                        new VehicleAttributeSnapshot("VIN", "JTDBR32E720123456", "REGISTRY_AGREEMENT", true)))));
    }

    @Test
    void theDraftOfASellerWhoseDataIsNotTheirsShowsNoRegistryData() {
        VehicleSnapshot vehicle = views.forOwnerView(listing).orElseThrow();

        assertFalse(vehicle.registryDataVisible());
        assertTrue(vehicle.attributes().isEmpty());
        assertFalse(vehicle.transferBlocked());
        assertNull(vehicle.transferBlockReason());
        assertNull(vehicle.registryCheckedAt());
        ListingVehicleResponse response = new ListingMapperImpl().toVehicleResponse(vehicle, true);
        assertFalse(response.registryDataVisible());
        assertTrue(response.attributes().isEmpty());
    }

    @Test
    void thePublicViewCarriesNoVehicleId() {
        // Security audit S4: the internal vehicle id is only for the owner and the backoffice.
        VehicleSnapshot vehicle = new VehicleSnapshot(vehicleId, "CR", "BCD123", "REGISTRY_VERIFIED", false, null, null,
                List.of(new VehicleAttributeSnapshot("BRAND", "Toyota", "REGISTRY_AGREEMENT", true),
                        new VehicleAttributeSnapshot("VIN", "JTDBR32E720123456", "REGISTRY_AGREEMENT", true)));

        ListingVehicleResponse publicView = new ListingMapperImpl().toVehicleResponse(vehicle, false);
        ListingVehicleResponse ownerView = new ListingMapperImpl().toVehicleResponse(vehicle, true);

        assertNull(publicView.id());
        assertEquals("CR", publicView.countryCode());
        assertEquals(vehicleId, ownerView.id());
    }

    @Test
    void theDraftOfASellerWhoseLookupProducedTheDataShowsIt() {
        when(port.ownsRegistryData(vehicleId, seller)).thenReturn(true);

        VehicleSnapshot vehicle = views.forOwnerView(listing).orElseThrow();

        assertTrue(vehicle.registryDataVisible());
        assertEquals(2, vehicle.attributes().size());
        assertTrue(vehicle.transferBlocked());
    }

    @Test
    void aListingPastTheDraftAndTheBackofficeSeeTheRegistryData() throws Exception {
        when(currentUser.isBackoffice()).thenReturn(true);
        assertTrue(views.forOwnerView(listing).orElseThrow().registryDataVisible());

        when(currentUser.isBackoffice()).thenReturn(false);
        Field status = Listing.class.getDeclaredField("status");
        status.setAccessible(true);
        for (ListingStatus past : List.of(ListingStatus.PENDING_REVIEW, ListingStatus.PUBLISHED, ListingStatus.PAUSED,
                ListingStatus.SOLD)) {
            status.set(listing, past);
            assertTrue(views.forOwnerView(listing).orElseThrow().registryDataVisible(), past.name());
        }
        status.set(listing, ListingStatus.REJECTED);
        assertFalse(views.forOwnerView(listing).orElseThrow().registryDataVisible());
    }
}
