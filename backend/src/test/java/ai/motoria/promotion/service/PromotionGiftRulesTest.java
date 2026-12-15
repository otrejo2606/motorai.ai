package ai.motoria.promotion.service;

import ai.motoria.promotion.domain.ListingPromotion;
import ai.motoria.promotion.domain.PromotionCredit;
import ai.motoria.promotion.domain.PromotionSource;
import ai.motoria.promotion.domain.PromotionStatus;
import ai.motoria.promotion.domain.RoundupTheme;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-captacion-mercado D7/D8/D9: free placements, credits, welcome campaign and roundup rotation. */
class PromotionGiftRulesTest {

    @Test
    void aGrantedPlacementIsActiveAndFree() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        ListingPromotion promotion = ListingPromotion.granted(UUID.randomUUID(), UUID.randomUUID(), 7,
                PromotionSource.WELCOME, "CRC", from);
        assertEquals(PromotionStatus.ACTIVE, promotion.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(promotion.getFee()));
        assertEquals(from.plus(Duration.ofDays(7)), promotion.getEndsAt());
        assertEquals(PromotionSource.WELCOME, promotion.getSource());
        assertThrows(IllegalArgumentException.class, () -> ListingPromotion.granted(UUID.randomUUID(),
                UUID.randomUUID(), 7, PromotionSource.PAID, "CRC", from));
    }

    @Test
    void aCreditIsUsedOnceAndExpires() {
        Instant now = Instant.now();
        PromotionCredit credit = PromotionCredit.issue(UUID.randomUUID(), 7, PromotionSource.REFERRAL,
                UUID.randomUUID(), now.plus(Duration.ofDays(180)));
        credit.use(UUID.randomUUID(), now);
        assertEquals(PromotionCredit.Status.USED, credit.statusAt(now));
        assertThrows(IllegalStateException.class, () -> credit.use(UUID.randomUUID(), now));

        PromotionCredit old = PromotionCredit.issue(UUID.randomUUID(), 7, PromotionSource.REFERRAL, null,
                now.minusSeconds(1));
        assertEquals(PromotionCredit.Status.EXPIRED, old.statusAt(now));
    }

    @Test
    void theWelcomeCampaignEndsOnItsDate() {
        PromotionGiftObserver observer = new PromotionGiftObserver();
        observer.welcomeEnabled = true;
        observer.welcomeUntil = Optional.empty();
        assertTrue(observer.welcomeActive(Instant.now()));
        observer.welcomeUntil = Optional.of("2026-12-31T23:59:59Z");
        assertTrue(observer.welcomeActive(Instant.parse("2026-12-15T00:00:00Z")));
        assertFalse(observer.welcomeActive(Instant.parse("2027-01-01T00:00:00Z")));
        observer.welcomeUntil = Optional.of("not a date");
        assertFalse(observer.welcomeActive(Instant.now()));
        observer.welcomeEnabled = false;
        observer.welcomeUntil = Optional.empty();
        assertFalse(observer.welcomeActive(Instant.now()));
    }

    @Test
    void theRoundupThemeRotatesEveryWeek() {
        Set<RoundupTheme> themes = EnumSet.noneOf(RoundupTheme.class);
        LocalDate monday = LocalDate.of(2027, 1, 4);
        for (int week = 0; week < 3; week++) {
            themes.add(SocialRoundupJob.themeFor(monday.plusWeeks(week)));
        }
        assertEquals(EnumSet.allOf(RoundupTheme.class), themes);
    }
}
