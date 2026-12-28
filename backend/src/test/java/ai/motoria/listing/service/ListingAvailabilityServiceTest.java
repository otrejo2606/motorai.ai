package ai.motoria.listing.service;

import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.event.ListingEventProducer;
import ai.motoria.listing.mapper.ListingMapper;
import ai.motoria.listing.repository.FavoriteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-captacion-mercado D3: the people who saved a listing hear about a price drop, at most once a day. */
class ListingAvailabilityServiceTest {

    ListingAvailabilityService service;
    Listing listing;
    UUID fan = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Corolla",
                "Description", BigDecimal.valueOf(10_000_000), "CRC", 50_000);
        listing.submitForReview();
        listing.publish();
        service = new ListingAvailabilityService();
        service.listingAccess = mock(ListingAccess.class);
        when(service.listingAccess.find(listing.getId())).thenReturn(listing);
        service.listingMapper = mock(ListingMapper.class);
        service.vehicleRegistryPort = mock(VehicleRegistryPort.class);
        service.listingVehicleViews = ListingVehicleViews.over(service.vehicleRegistryPort);
        when(service.vehicleRegistryPort.findVehicle(any())).thenReturn(Optional.empty());
        service.listingEventProducer = mock(ListingEventProducer.class);
        service.favoriteRepository = mock(FavoriteRepository.class);
        // The seller saving their own listing never gets the notice.
        when(service.favoriteRepository.usersOf(listing.getId())).thenReturn(List.of(fan, listing.getSellerId()));
        service.notificationPort = mock(NotificationPort.class);
    }

    @Test
    void aDropNotifiesTheFansOncePerDay() {
        service.changePrice(listing.getId(), BigDecimal.valueOf(9_500_000));
        service.changePrice(listing.getId(), BigDecimal.valueOf(9_000_000));

        verify(service.notificationPort, times(1)).notify(eq(fan), eq(NotificationType.PRICE_DROP), anyString(),
                anyString(), eq("/listings/" + listing.getId()));
        verify(service.notificationPort, never()).notify(eq(listing.getSellerId()), any(), anyString(), anyString(),
                anyString());
    }

    @Test
    void aRaiseNotifiesNobody() {
        service.changePrice(listing.getId(), BigDecimal.valueOf(11_000_000));
        verify(service.notificationPort, never()).notify(any(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void aDropOfAHiddenPriceNotifiesNobody() {
        // «Precio a consultar»: the price is not public, not even to who saved the listing.
        listing.applySegment(true, false, true);

        service.changePrice(listing.getId(), BigDecimal.valueOf(9_500_000));

        verify(service.notificationPort, never()).notify(any(), any(), anyString(), anyString(), anyString());
    }
}
