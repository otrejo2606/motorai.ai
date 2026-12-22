package ai.motoria.listing.service;

import ai.motoria.common.port.ListingCopyPort;
import ai.motoria.common.port.ListingCopyRequest;
import ai.motoria.common.port.ListingCopySuggestion;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ListingCopyAssistServiceTest {

    @Test
    void beforeTheRegistryCheckTheTitleUsesTheDeclaredVehicle() {
        Listing listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR,
                null, null, BigDecimal.valueOf(8_500_000), "CRC", 90_000);
        listing.declareVehicle("Toyota", "Corolla", 2018, Fuel.GASOLINE);
        ListingCopyAssistService service = new ListingCopyAssistService();
        service.listingAccess = mock(ListingAccess.class);
        service.vehicleRegistryPort = mock(VehicleRegistryPort.class);
        service.listingVehicleViews = ListingVehicleViews.over(service.vehicleRegistryPort);
        service.listingCopyPort = mock(ListingCopyPort.class);
        when(service.listingAccess.find(listing.getId())).thenReturn(listing);
        when(service.vehicleRegistryPort.findVehicle(any())).thenReturn(Optional.empty());
        when(service.listingCopyPort.suggest(any())).thenReturn(new ListingCopySuggestion(UUID.randomUUID(), "t", "d"));

        service.suggest(listing.getId(), "es");

        ArgumentCaptor<ListingCopyRequest> request = ArgumentCaptor.forClass(ListingCopyRequest.class);
        verify(service.listingCopyPort).suggest(request.capture());
        assertEquals("Toyota", request.getValue().registryAttributes().get("BRAND"));
        assertEquals("Corolla", request.getValue().registryAttributes().get("MODEL"));
        assertEquals("2018", request.getValue().registryAttributes().get("YEAR"));
    }
}
