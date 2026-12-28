package ai.motoria.promotion.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.ListingPromotionSnapshot;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

final class PromotionFixtures {

    private PromotionFixtures() {
    }

    static ListingPromotionSnapshot listing(UUID listingId, UUID sellerId, ListingStatus status, Instant featuredUntil) {
        return new ListingPromotionSnapshot(listingId, sellerId, status, "CR", "Toyota Corolla 2021",
                "Toyota", "Corolla", 2021, 45000, new BigDecimal("11450000"), "CRC", "SAN_JOSE", "AUTOMATIC",
                "GASOLINE", "MOTORIA_CERTIFIED", featuredUntil, List.of(
                photo("VIN"), photo("FRONT"), photo("DASHBOARD_ODOMETER"), photo("FRONT_LEFT"), photo("REAR"),
                photo("ENGINE"), photo("INTERIOR_FRONT"), photo("TIRES")));
    }

    static ListingPromotionSnapshot.Photo photo(String slot) {
        return new ListingPromotionSnapshot.Photo(slot, UUID.randomUUID(),
                "https://cdn.motoria.test/public/" + slot.toLowerCase() + ".jpg");
    }

    static PromotionSettings settings() {
        PromotionSettings settings = new PromotionSettings();
        settings.featured7Fee = java.util.Optional.of(new BigDecimal("9900"));
        settings.featured15Fee = java.util.Optional.empty();
        settings.currency = "CRC";
        settings.networks = java.util.Optional.of("INSTAGRAM,FACEBOOK,TIKTOK");
        settings.hashtags = "#Motoria #CarrosCostaRica";
        settings.portalBaseUrl = "https://motoriacr.com/";
        return settings;
    }
}
