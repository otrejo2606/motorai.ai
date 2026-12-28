package ai.motoria.listing.service;

import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.HiddenListing;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.exception.ListingNotFoundException;
import ai.motoria.listing.repository.HiddenListingRepository;
import ai.motoria.listing.repository.ListingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** «No me interesa» synchronized for signed-in people: idempotent, merged at sign-in, at most 500. */
class HiddenListingServiceTest {

    private final HiddenListingRepository hidden = mock(HiddenListingRepository.class);
    private final ListingRepository listings = mock(ListingRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID userId = UUID.randomUUID();
    private HiddenListingService service;

    @BeforeEach
    void setUp() {
        service = new HiddenListingService();
        service.hiddenRepository = hidden;
        service.listingRepository = listings;
        service.currentUser = currentUser;
        when(currentUser.id()).thenReturn(userId);
        when(hidden.findByIdOptional(any())).thenReturn(Optional.empty());
    }

    private static Listing listing() {
        return Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Title", "Description",
                BigDecimal.valueOf(10_000_000), "CRC", 50_000);
    }

    @Test
    void hidingIsIdempotent() {
        Listing listing = listing();
        when(hidden.findByIdOptional(new HiddenListing.Key(userId, listing.getId())))
                .thenReturn(Optional.of(HiddenListing.of(userId, listing.getId(), java.time.Instant.now())));

        service.hide(listing.getId());

        verify(hidden, never()).persist(any(HiddenListing.class));
    }

    @Test
    void hidingAnUnknownListingIsNotFound() {
        UUID unknown = UUID.randomUUID();
        when(listings.findByIdOptional(unknown)).thenReturn(Optional.empty());

        assertThrows(ListingNotFoundException.class, () -> service.hide(unknown));
    }

    @Test
    void pastTheLimitTheOldestAreDropped() {
        Listing listing = listing();
        when(listings.findByIdOptional(listing.getId())).thenReturn(Optional.of(listing));
        when(hidden.countFor(userId)).thenReturn(501L);

        service.hide(listing.getId());

        verify(hidden).persist(any(HiddenListing.class));
        verify(hidden).trim(userId, HiddenListingService.MAX_HIDDEN);
    }

    @Test
    void theMergeSkipsKnownAndMissingListingsAndKeepsTheBrowserOrder() {
        Listing first = listing();
        Listing second = listing();
        UUID already = UUID.randomUUID();
        UUID missing = UUID.randomUUID();
        when(hidden.listingIds(userId, HiddenListingService.MAX_HIDDEN)).thenReturn(List.of(already));
        when(listings.findByIds(anyList())).thenReturn(List.of(second, first));

        service.merge(List.of(first.getId(), already, missing, second.getId(), first.getId()));

        ArgumentCaptor<HiddenListing> saved = ArgumentCaptor.forClass(HiddenListing.class);
        verify(hidden, times(2)).persist(saved.capture());
        List<HiddenListing> rows = new ArrayList<>(saved.getAllValues());
        assertEquals(first.getId(), rows.get(0).getId().getListingId());
        assertEquals(second.getId(), rows.get(1).getId().getListingId());
        assertTrue(rows.get(0).getCreatedAt().isBefore(rows.get(1).getCreatedAt()));
    }

    @Test
    void aMergeOfOnlyKnownIdsSavesNothing() {
        UUID already = UUID.randomUUID();
        when(hidden.listingIds(userId, HiddenListingService.MAX_HIDDEN)).thenReturn(List.of(already));
        when(listings.findByIds(anyList())).thenReturn(List.of());

        assertEquals(List.of(already), service.merge(List.of(already)));
        verify(hidden, never()).persist(any(HiddenListing.class));
    }

    @Test
    void showingDeletesTheRow() {
        UUID id = UUID.randomUUID();
        service.show(id);
        verify(hidden).deleteById(new HiddenListing.Key(userId, id));
    }
}
