package ai.motoria.listing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Seller statistics of one listing (add-captacion-mercado D5). {@code daily} has the last 30 days, oldest first.
 * {@code similarAvgViews30d} is null without comparable listings; {@code pricePosition} (0 = bottom of the
 * recommended range, 100 = top; can fall outside) is null without a range. The exit clicks of «Escribir al vendedor»
 * and «Pedir verificación» (add-plan-maestro-comercial D3) cover the same 30 days.
 */
public record ListingStatsResponse(
        UUID listingId,
        long views7d,
        long views30d,
        long viewsTotal,
        List<DailyViews> daily,
        long favorites,
        Double similarAvgViews30d,
        long similarCount,
        BigDecimal priceMin,
        BigDecimal priceMax,
        BigDecimal price,
        String currency,
        Integer pricePosition,
        Instant featuredUntil,
        Instant publishedAt,
        Instant availabilityConfirmedAt,
        long sellerWhatsappClicks30d,
        long verifyClicks30d,
        boolean sellerWhatsapp,
        String publicCode) {

    public record DailyViews(LocalDate day, int views) {
    }
}
