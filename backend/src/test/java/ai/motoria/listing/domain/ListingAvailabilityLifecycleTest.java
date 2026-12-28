package ai.motoria.listing.domain;

import ai.motoria.common.domain.ListingStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-captacion-mercado D1/D3: valid until sold and price changes of a published listing. */
class ListingAvailabilityLifecycleTest {

    private static Listing published() {
        Listing listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Title",
                "Description", BigDecimal.valueOf(10_000_000), "CRC", 50_000);
        listing.submitForReview();
        listing.publish();
        return listing;
    }

    @Test
    void silenceAfterTheRemindersPausesAndConfirmingReactivates() {
        Listing listing = published();
        Instant now = Instant.now();
        listing.availabilityReminderSent(now);
        listing.availabilityReminderSent(now.plus(Duration.ofDays(7)));
        assertEquals(2, listing.getAvailabilityReminders());
        listing.pauseForSilence(now.plus(Duration.ofDays(14)));
        assertEquals(ListingStatus.PAUSED, listing.getStatus());
        assertTrue(listing.isActive());

        listing.reactivate(now.plus(Duration.ofDays(20)));
        assertEquals(ListingStatus.PUBLISHED, listing.getStatus());
        assertEquals(0, listing.getAvailabilityReminders());
        assertNull(listing.getPausedAt());
        assertEquals(now.plus(Duration.ofDays(20)), listing.availabilityCycleStart());
    }

    @Test
    void onlyAPausedListingCanBeReactivated() {
        assertThrows(IllegalStateException.class, () -> published().reactivate(Instant.now()));
    }

    @Test
    void aPausedListingCanBeSoldSayingHow() {
        Listing listing = published();
        listing.pauseForSilence(Instant.now());
        listing.markSold(SoldVia.MOTORIA, Instant.now());
        assertEquals(ListingStatus.SOLD, listing.getStatus());
        assertEquals(SoldVia.MOTORIA, listing.getSoldVia());
        assertFalse(listing.isActive());
    }

    @Test
    void aDropKeepsTheHighestRecentPriceAndARaiseClearsTheLabel() {
        Listing listing = published();
        Instant now = Instant.now();
        assertTrue(listing.changePublishedPrice(BigDecimal.valueOf(9_500_000), now));
        assertTrue(listing.changePublishedPrice(BigDecimal.valueOf(9_000_000), now.plusSeconds(60)));
        assertEquals(0, BigDecimal.valueOf(10_000_000).compareTo(listing.getPreviousPrice()));
        assertEquals(now.plusSeconds(60), listing.getAvailabilityConfirmedAt());

        assertFalse(listing.changePublishedPrice(BigDecimal.valueOf(9_800_000), now.plusSeconds(120)));
        assertNull(listing.getPreviousPrice());
        assertNull(listing.getPriceDroppedAt());
        assertThrows(IllegalArgumentException.class,
                () -> listing.changePublishedPrice(BigDecimal.valueOf(9_800_000), now.plusSeconds(180)));
    }

    @Test
    void aDraftCannotChangeItsPriceThisWay() {
        Listing draft = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "T", "D",
                BigDecimal.TEN, "CRC", 1);
        assertThrows(IllegalStateException.class, () -> draft.changePublishedPrice(BigDecimal.ONE, Instant.now()));
    }
}
