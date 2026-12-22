package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.event.ListingEventProducer;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.exception.ListingInvalidStateException;
import ai.motoria.listing.mapper.ListingMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Backoffice review: the analyst sends a listing waiting for review back to the seller with a reason. */
class ListingReturnToSellerTest {

    ListingService service;
    Listing listing;
    UUID analyst = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Corolla",
                "Description", BigDecimal.valueOf(10_000_000), "CRC", 50_000);
        listing.declareVehicle("Toyota", "Corolla", 2018, null);
        listing.submitForReview();
        service = new ListingService();
        service.listingAccess = mock(ListingAccess.class);
        when(service.listingAccess.find(listing.getId())).thenReturn(listing);
        service.currentUser = mock(CurrentUser.class);
        when(service.currentUser.id()).thenReturn(analyst);
        service.listingMapper = mock(ListingMapper.class);
        service.vehicleRegistryPort = mock(VehicleRegistryPort.class);
        service.listingVehicleViews = ListingVehicleViews.over(service.vehicleRegistryPort);
        when(service.vehicleRegistryPort.findVehicle(any())).thenReturn(Optional.empty());
        service.listingEventProducer = mock(ListingEventProducer.class);
        service.publicationSettings = mock(ListingPublicationSettings.class);
        service.notificationPort = mock(NotificationPort.class);
    }

    @Test
    void returnsTheListingToDraftAndTellsTheSellerWhy() {
        service.returnToSeller(listing.getId(), "  La foto del odómetro está borrosa.  ");

        assertEquals(ListingStatus.DRAFT, listing.getStatus());
        verify(service.listingEventProducer).listingUpdated(listing);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(service.notificationPort).notify(eq(listing.getSellerId()), eq(NotificationType.LISTING_RETURNED),
                anyString(), body.capture(), eq("/sell?listingId=" + listing.getId()));
        assertTrue(body.getValue().contains("La foto del odómetro está borrosa."));
    }

    @Test
    void aReasonIsRequired() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class,
                () -> service.returnToSeller(listing.getId(), "   "));
        assertEquals(ListingErrorCodes.LISTING_RETURN_REASON_REQUIRED, error.getCode());
        assertEquals(ListingStatus.PENDING_REVIEW, listing.getStatus());
    }

    @Test
    void anAnalystNeverReviewsTheirOwnListing() {
        when(service.currentUser.id()).thenReturn(listing.getSellerId());
        ForbiddenOperationException error = assertThrows(ForbiddenOperationException.class,
                () -> service.returnToSeller(listing.getId(), "Falta una foto."));
        assertEquals(ListingErrorCodes.LISTING_SELF_REVIEW_FORBIDDEN, error.getCode());
    }

    @Test
    void onlyAListingWaitingForReviewCanBeReturned() {
        listing.returnToDraft();
        assertThrows(ListingInvalidStateException.class, () -> service.returnToSeller(listing.getId(), "Falta una foto."));
        verify(service.notificationPort, never()).notify(any(), any(), anyString(), anyString(), anyString());
    }
}
