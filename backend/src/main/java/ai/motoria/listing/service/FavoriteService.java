package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.Favorite;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.dto.ListingSummaryResponse;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.exception.ListingNotFoundException;
import ai.motoria.listing.mapper.ListingMapper;
import ai.motoria.listing.repository.FavoriteRepository;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Listings a person saved (add-captacion-mercado D3). Saving is idempotent; only a published listing can be saved, and
 * the list shows only the ones still published.
 */
@ApplicationScoped
public class FavoriteService {

    static final int MAX_FAVORITES = 500;

    @Inject
    FavoriteRepository favoriteRepository;

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingMapper listingMapper;

    @Inject
    CurrentUser currentUser;

    @Transactional
    public void add(UUID listingId) {
        UUID userId = currentUser.id();
        Listing listing = listingRepository.findByIdOptional(listingId)
                .orElseThrow(() -> new ListingNotFoundException(listingId));
        if (listing.getStatus() != ListingStatus.PUBLISHED) {
            throw new BusinessRuleException(ListingErrorCodes.FAVORITE_LISTING_NOT_AVAILABLE,
                    "Only a published listing can be saved");
        }
        Favorite.Key key = new Favorite.Key(userId, listingId);
        if (favoriteRepository.findByIdOptional(key).isPresent()) {
            return;
        }
        if (favoriteRepository.count("id.userId", userId) >= MAX_FAVORITES) {
            throw new BusinessRuleException(ListingErrorCodes.FAVORITE_LISTING_NOT_AVAILABLE,
                    "At most " + MAX_FAVORITES + " saved listings");
        }
        favoriteRepository.persist(Favorite.of(userId, listingId, Instant.now()));
    }

    @Transactional
    public void remove(UUID listingId) {
        favoriteRepository.deleteById(new Favorite.Key(currentUser.id(), listingId));
    }

    @Transactional
    public List<UUID> ids() {
        return favoriteRepository.listingIds(currentUser.id());
    }

    @Transactional
    public PageResponse<ListingSummaryResponse> list(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        UUID userId = currentUser.id();
        List<UUID> ids = favoriteRepository.publishedListingIds(userId, safePage, safeSize);
        Map<UUID, Listing> byId = listingRepository.findByIds(ids).stream()
                .collect(Collectors.toMap(Listing::getId, Function.identity()));
        List<ListingSummaryResponse> items = ids.stream().filter(byId::containsKey)
                .map(id -> listingMapper.toSummary(byId.get(id))).toList();
        return new PageResponse<>(items, safePage, safeSize, favoriteRepository.countPublished(userId));
    }
}
