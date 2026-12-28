package ai.motoria.listing.service;

import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.PriceRange;
import ai.motoria.listing.dto.ListingStatsResponse;
import ai.motoria.listing.dto.ListingStatsResponse.DailyViews;
import ai.motoria.listing.repository.FavoriteRepository;
import ai.motoria.listing.repository.ListingViewRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the seller sees about a listing (add-captacion-mercado D5): views, saves, how it compares with similar listings
 * and where its price sits in the recommended range, so the seller knows when to adjust the price or feature it.
 */
@ApplicationScoped
public class ListingStatsService {

    static final int DAYS = 30;
    static final int MIN_PEERS = 3;

    @Inject
    ListingAccess listingAccess;

    @Inject
    ListingViewRepository listingViewRepository;

    @Inject
    FavoriteRepository favoriteRepository;

    @Transactional
    public ListingStatsResponse stats(UUID listingId) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        LocalDate today = LocalDate.now(ListingViewCounter.COSTA_RICA);
        LocalDate from = today.minusDays(DAYS - 1);
        Map<LocalDate, Integer> byDay = listingViewRepository.daily(listingId, from);
        List<DailyViews> daily = new ArrayList<>(DAYS);
        long views7d = 0;
        long views30d = 0;
        for (LocalDate day = from; !day.isAfter(today); day = day.plusDays(1)) {
            int views = byDay.getOrDefault(day, 0);
            daily.add(new DailyViews(day, views));
            views30d += views;
            if (!day.isBefore(today.minusDays(6))) {
                views7d += views;
            }
        }
        Object[] peers = listingViewRepository.peerAverage(listingId, listing.getBrand(), listing.getModel(),
                listing.getCategory() == null ? null : listing.getCategory().name(), from, MIN_PEERS);
        long[] clicks = listingViewRepository.clicks(listingId, from);
        PriceRange range = listing.getRecommendedPriceRange();
        BigDecimal min = range == null ? null : range.getMin();
        BigDecimal max = range == null ? null : range.getMax();
        return new ListingStatsResponse(
                listingId,
                views7d,
                views30d,
                listingViewRepository.total(listingId),
                daily,
                favoriteRepository.countFor(listingId),
                (Double) peers[0],
                ((Number) peers[1]).longValue(),
                min,
                max,
                listing.getPrice(),
                listing.getCurrency(),
                position(listing.getPrice(), min, max),
                listing.featuredUntil(Instant.now()).orElse(null),
                listing.getPublishedAt(),
                listing.getAvailabilityConfirmedAt(),
                clicks[0],
                clicks[1],
                listing.getContactWhatsapp() != null,
                listing.getPublicCode());
    }

    static Integer position(BigDecimal price, BigDecimal min, BigDecimal max) {
        if (price == null || min == null || max == null || max.compareTo(min) <= 0) {
            return null;
        }
        return price.subtract(min).multiply(BigDecimal.valueOf(100))
                .divide(max.subtract(min), 0, RoundingMode.HALF_UP).intValue();
    }
}
