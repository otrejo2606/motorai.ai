package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.PartsForServicesPort;
import ai.motoria.common.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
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
 * Audit S5: the size sets the price, so the one the server derives from the car of Mi Garaje or from the listing wins
 * over the one the client sends; the client's size is taken only when nothing can be derived, and then it is flagged.
 */
class VehicleResolverTest {

    private final VehicleResolver resolver = new VehicleResolver();
    private final UUID owner = UUID.randomUUID();
    private final GarageVehiclesPort.GarageVehicle car = mock(GarageVehiclesPort.GarageVehicle.class);
    private final MarketListing listing = mock(MarketListing.class);
    private final UUID carId = UUID.randomUUID();
    private final UUID listingId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        resolver.garage = mock(GarageVehiclesPort.class);
        resolver.listings = mock(ListingMarketPort.class);
        resolver.parts = mock(PartsForServicesPort.class);
        resolver.currentUser = mock(CurrentUser.class);
        when(resolver.currentUser.optionalId()).thenReturn(Optional.of(owner));
        when(car.id()).thenReturn(carId);
        when(car.title()).thenReturn("Toyota Hilux 2020");
        when(car.makeCode()).thenReturn("toyota");
        when(car.modelCode()).thenReturn("hilux");
        when(car.modelYear()).thenReturn(2020);
        when(resolver.garage.carsOf(owner)).thenReturn(List.of(car));
        when(listing.id()).thenReturn(listingId);
        when(listing.isPublished()).thenReturn(true);
        when(listing.title()).thenReturn("Toyota Prado 2019");
        when(resolver.listings.findListing(listingId)).thenReturn(Optional.of(listing));
    }

    @Test
    void theSizeOfAGarageCarComesFromItsModelNotFromTheClient() {
        when(resolver.parts.bodyType("toyota", "hilux", 2020)).thenReturn(Optional.of("PICKUP"));

        VehicleResolver.Resolved resolved = resolver.resolve(new ServiceRequests.VehicleRef(carId, null,
                VehicleSize.COMPACT));

        assertEquals(VehicleSize.LARGE, resolved.size(), "a smaller size sent by the client does not lower the price");
        assertFalse(resolved.sizeDeclared());
        assertEquals("LARGE", resolved.view().size());
        assertTrue(resolved.view().sizeVerified());
    }

    @Test
    void theSizeOfAListingComesFromItsBodyAndSeatsNotFromTheClient() {
        when(listing.bodyType()).thenReturn("SUV");
        when(listing.seats()).thenReturn(7);

        VehicleResolver.Resolved resolved = resolver.resolve(new ServiceRequests.VehicleRef(null, listingId,
                VehicleSize.COMPACT));

        assertEquals(VehicleSize.LARGE, resolved.size());
        assertFalse(resolved.sizeDeclared());
        assertTrue(resolved.view().sizeVerified());
    }

    @Test
    void aGarageCarOfAnUnknownModelTakesTheDeclaredSizeAndFlagsIt() {
        when(resolver.parts.bodyType(any(), any(), any())).thenReturn(Optional.empty());

        VehicleResolver.Resolved declared = resolver.resolve(new ServiceRequests.VehicleRef(carId, null,
                VehicleSize.SEDAN));
        VehicleResolver.Resolved unknown = resolver.resolve(new ServiceRequests.VehicleRef(carId, null, null));

        assertEquals(VehicleSize.SEDAN, declared.size());
        assertTrue(declared.sizeDeclared());
        assertFalse(declared.view().sizeVerified());
        assertNull(unknown.size(), "the customer still has to choose");
        assertFalse(unknown.sizeDeclared());
    }

    @Test
    void aVehicleDeclaredByHandIsAlwaysFlagged() {
        VehicleResolver.Resolved manual = resolver.resolve(new ServiceRequests.VehicleRef(null, null,
                VehicleSize.COMPACT));

        assertEquals(VehicleSize.COMPACT, manual.size());
        assertTrue(manual.sizeDeclared());
        assertEquals("MANUAL", manual.view().source());
        assertFalse(manual.view().sizeVerified());
        assertFalse(resolver.resolve(null).sizeDeclared());
    }

    @Test
    void anotherPersonsGarageCarIsStillNotFound() {
        assertThrows(NotFoundException.class, () -> resolver.resolve(new ServiceRequests.VehicleRef(
                UUID.randomUUID(), null, VehicleSize.COMPACT)));
    }
}
