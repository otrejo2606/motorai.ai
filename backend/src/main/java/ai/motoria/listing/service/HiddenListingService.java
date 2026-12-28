package ai.motoria.listing.service;

import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.HiddenListing;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.exception.ListingNotFoundException;
import ai.motoria.listing.repository.HiddenListingRepository;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * «No me interesa» of a signed-in person: listings hidden from their search results, synchronized between devices.
 * At most {@link #MAX_HIDDEN} per person; past that, the oldest are dropped (as the browser list does), so hiding
 * never fails. Hiding is idempotent and any listing may be hidden, whatever its status.
 */
@ApplicationScoped
public class HiddenListingService {

    public static final int MAX_HIDDEN = 500;

    @Inject
    HiddenListingRepository hiddenRepository;

    @Inject
    ListingRepository listingRepository;

    @Inject
    CurrentUser currentUser;

    @Transactional
    public List<UUID> ids() {
        return hiddenRepository.listingIds(currentUser.id(), MAX_HIDDEN);
    }

    @Transactional
    public void hide(UUID listingId) {
        UUID userId = currentUser.id();
        if (hiddenRepository.findByIdOptional(new HiddenListing.Key(userId, listingId)).isPresent()) {
            return;
        }
        listingRepository.findByIdOptional(listingId).orElseThrow(() -> new ListingNotFoundException(listingId));
        hiddenRepository.persist(HiddenListing.of(userId, listingId, Instant.now()));
        trim(userId);
    }

    /**
     * Merges the browser list at sign-in: ids already hidden or of listings that no longer exist are skipped, the
     * order of the browser (oldest first) is kept, and the result is the whole synchronized list.
     */
    @Transactional
    public List<UUID> merge(List<UUID> listingIds) {
        UUID userId = currentUser.id();
        List<UUID> incoming = List.copyOf(new LinkedHashSet<>(listingIds == null ? List.<UUID>of() : listingIds.stream()
                .filter(Objects::nonNull).toList()));
        if (incoming.size() > MAX_HIDDEN) {
            incoming = incoming.subList(incoming.size() - MAX_HIDDEN, incoming.size());
        }
        Set<UUID> already = new HashSet<>(hiddenRepository.listingIds(userId, MAX_HIDDEN));
        List<UUID> fresh = incoming.stream().filter(id -> !already.contains(id)).toList();
        Set<UUID> existing = new HashSet<>(listingRepository.findByIds(fresh).stream().map(Listing::getId).toList());
        Instant base = Instant.now();
        int order = 0;
        for (UUID id : fresh) {
            if (existing.contains(id)) {
                // One microsecond apart so the browser order survives the «newest first» trim.
                hiddenRepository.persist(HiddenListing.of(userId, id, base.plusNanos(1_000L * order++)));
            }
        }
        if (order > 0) {
            hiddenRepository.flush();
            trim(userId);
        }
        return hiddenRepository.listingIds(userId, MAX_HIDDEN);
    }

    @Transactional
    public void show(UUID listingId) {
        hiddenRepository.deleteById(new HiddenListing.Key(currentUser.id(), listingId));
    }

    private void trim(UUID userId) {
        if (hiddenRepository.countFor(userId) > MAX_HIDDEN) {
            hiddenRepository.trim(userId, MAX_HIDDEN);
        }
    }
}
